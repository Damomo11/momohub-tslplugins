package dev.loottracker;

import dev.momohub.store.runtime.StoreServux;
import java.util.Map;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Reuse the channel owner's actual payload class. Registering another Fabric codec
 * would collide with MomoHub, MiniHUD or Litematica. Never switch the store's
 * active channel or modify an incoming packet.
 */
public final class Servux {
    static final Identifier LITE=Identifier.fromNamespaceAndPath("servux","litematics");
    static final Identifier ENTITY=Identifier.fromNamespaceAndPath("servux","entity_data");
    private static final String CAMERA="dev.momohub.camera.network.ServuxBlockEntityClient$ServuxPayload";
    private static final String MINI="fi.dy.masa.minihud.network.ServuxEntitiesPacket";
    private static final String LITEMATICA="fi.dy.masa.litematica.network.ServuxLitematicaPacket";
    private static final String WIRE=StoreServux.class.getName()+"$Wire";
    private static volatile Servux active;
    private final Identifier channel;
    private final Factory factory;
    private interface Factory {
        CustomPacketPayload create(BlockPos pos) throws ReflectiveOperationException;
    }

    private Servux(Identifier channel,Factory factory) {
        this.channel=channel;
        this.factory=factory;
    }

    static void close() { active=null; }

    static boolean start(Identifier id) {
        close();
        if(!ClientPlayNetworking.canSend(id)) return false;
        try {
            active=new Servux(id,factory(id));
            if(request(null)) return true;
        } catch(ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            // The channel owner may be absent or use an incompatible API.
        }
        close();
        return false;
    }

    private static Factory factory(Identifier id) throws ReflectiveOperationException {
        var owned=StoreServux.class.getDeclaredField("owned");
        owned.setAccessible(true);
        Object type=((Map<?,?>)owned.get(null)).get(id);
        var version=new CompoundTag();
        version.putInt("version",2);
        if(type!=null) {
            var ctor=Class.forName(WIRE).getDeclaredConstructor(CustomPacketPayload.Type.class,
                int.class,BlockPos.class,CompoundTag.class);
            ctor.setAccessible(true);
            return pos->(CustomPacketPayload)ctor.newInstance(type,pos==null?2:3,pos,version);
        }
        if(id.equals(ENTITY) && !FabricLoader.getInstance().isModLoaded("minihud")) {
            var owner=Class.forName(CAMERA);
            var meta=owner.getMethod("metadataRequest");
            var block=owner.getMethod("blockEntityRequest",BlockPos.class);
            return pos->(CustomPacketPayload)(pos==null?meta.invoke(null):block.invoke(null,pos));
        }
        String name=id.equals(LITE)?LITEMATICA:MINI;
        var owner=Class.forName(name);
        var block=owner.getMethod("BlockEntityRequest",BlockPos.class);
        var ctor=Class.forName(name+"$Payload").getConstructor(owner);
        int protocol=2;
        try { protocol=Math.clamp(owner.getField("PROTOCOL_VERSION").getInt(null),1,2); }
        catch(NoSuchFieldException ignored) {}
        Object metadata;
        try {
            version.putInt("version",protocol);
            metadata=owner.getMethod("MetadataRequest",CompoundTag.class).invoke(null,version);
        } catch(NoSuchMethodException newer) {
            var tag=Class.forName("fi.dy.masa.malilib.util.data.tag.CompoundData");
            Object data=tag.getConstructor().newInstance();
            tag.getMethod("putInt",String.class,int.class).invoke(data,"version",protocol);
            metadata=owner.getMethod("MetadataRequest",tag).invoke(null,data);
        }
        Object handshake=metadata;
        return pos->(CustomPacketPayload)ctor.newInstance(pos==null?handshake:block.invoke(null,pos));
    }

    static boolean request(BlockPos pos) {
        try {
            ClientPlayNetworking.send(active.factory.create(pos));
            return true;
        } catch(ReflectiveOperationException | RuntimeException | LinkageError failure) {
            return false;
        }
    }

    private static Object field(Object object,String name) throws ReflectiveOperationException {
        var field=object.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(object);
    }

    public static void receive(CustomPacketPayload payload) {
        Servux link=active;
        if(link==null || !link.channel.equals(payload.type().id())) return;
        try {
            int kind;
            BlockPos pos;
            Object data;
            String name=payload.getClass().getName();
            if(name.equals(WIRE) || name.equals(CAMERA)) {
                kind=(int)field(payload,name.equals(WIRE)?"kind":"packetType");
                if(kind!=1 && kind!=5) return;
                pos=(BlockPos)field(payload,"pos");
                data=field(payload,name.equals(WIRE)?"tag":"nbt");
            } else {
                Object packet=payload.getClass().getMethod("data").invoke(payload);
                var owner=packet.getClass();
                kind=(int)owner.getMethod("getPacketType").invoke(packet);
                if(kind!=1 && kind!=5) return;
                pos=kind==5?(BlockPos)owner.getMethod("getPos").invoke(packet):null;
                data=kind==5?owner.getMethod("getCompound").invoke(packet):null;
                if(data!=null && !(data instanceof CompoundTag)) {
                    var converter=Class.forName("fi.dy.masa.malilib.util.data.tag.converter.DataConverterNbt");
                    data=converter.getMethod("toVanillaCompound",data.getClass()).invoke(null,data);
                }
            }
            CompoundTag tag=data instanceof CompoundTag c?c.copy():null;
            Minecraft.getInstance().execute(()->{
                if(active==link) Tracker.reply(kind,pos,tag);
            });
        } catch(ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            // Unknown packets never affect the owner's receiver. The tracker handles timeouts.
        }
    }
}
