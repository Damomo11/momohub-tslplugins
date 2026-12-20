package dev.quickportal;

import dev.momohub.plugin.Plugins;
import dev.quickportal.mixin.PortalPredictionAccess;
import dev.quickportal.mixin.PortalMiningDelayAccess;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import static net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK;
import static net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Client-side portal frame selection and ordinary mining interactions. */
public final class PortalCleanup {
    private static final int MAX_SELECTION=256;
    private static final double SELECTION_RANGE=128.0;
    private static final int INSTANT_BATCH=8;
    private static final int RED=0xFFFF484F;
    private static final Map<BlockPos,Target> selected=new LinkedHashMap<>();
    private static ClientLevel world;
    private static boolean active;
    private static boolean captured;
    private static Brush brush;
    private static BlockPos mining;
    private static int miningSlot=-1;
    private static String waitReason;
    private static int waitTicks;

    private enum Brush { ADD, REMOVE }
    private static final class Target {
        int clearTicks;
        int missingTicks;
        int settledTicks;
        boolean tapped;
    }

    private PortalCleanup() {}

    public static void configure() {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("momohub","portal_selection"),(graphics,delta)->{
            var client=Minecraft.getInstance();
            if(world!=client.level || !playing(client)) return;
            if(!enabled()) return;
            if(captured) brushAt(aimed(client));
            if(selected.isEmpty()) return;
            var visible=new ArrayList<BlockPos>();
            for(BlockPos pos:selected.keySet())
                if(loaded(world,pos) && obsidian(world,pos)) visible.add(pos);
            if(!visible.isEmpty()) WorldOutlines.drawBlockOutlines(graphics,client.gameRenderer,visible,RED);
        });
    }

    public static boolean middle(Minecraft client,boolean pressed) {
        if(!pressed) {
            boolean consumed=captured;
            captured=false;
            brush=null;
            return consumed;
        }
        if(!enabled() || !playing(client)) return false;
        syncContext(client,true);
        stopMining(client);
        captured=true;
        brush=null;
        brushAt(aimed(client));
        return true;
    }

    private static void brushAt(BlockPos pos) {
        if(pos==null) return;
        if(brush==null) brush=selected.containsKey(pos)?Brush.REMOVE:Brush.ADD;
        if(brush==Brush.REMOVE) selected.remove(pos);
        else if(brush==Brush.ADD && selected.size()<MAX_SELECTION) selected.computeIfAbsent(pos,p->new Target());
    }

    private static boolean playing(Minecraft client) {
        return client.level!=null && client.player!=null && client.gameMode!=null && client.player.isAlive()
            && !client.player.isSpectator() && client.screen==null && client.isWindowActive() && client.mouseHandler.isMouseGrabbed();
    }

    private static BlockPos aimed(Minecraft client) {
        BlockPos hit=obsidianHit(client,client.hitResult);
        if(hit!=null) return hit;
        return obsidianHit(client,client.player.pick(SELECTION_RANGE,1.0F,false));
    }

    private static BlockPos obsidianHit(Minecraft client,HitResult result) {
        if(result instanceof BlockHitResult hit && hit.getType()==HitResult.Type.BLOCK) {
            BlockPos pos=hit.getBlockPos();
            if(loaded(client.level,pos) && obsidian(client.level,pos)) return pos.immutable();
        }
        return null;
    }

    public static boolean ownsMining(Minecraft client,boolean manualAttack) {
        if(mining==null) return false;
        if(manualAttack || client.options.keyAttack.isDown()) {
            // Hand ownership back to vanilla without aborting the player's new attack.
            mining=null;
            miningSlot=-1;
            return false;
        }
        return playing(client) && client.level==world && enabled();
    }

    public static void tick(Minecraft client) {
        boolean enabled=enabled();
        syncContext(client,enabled);
        if(world==null || !enabled) {
            stopMining(client);
            report(client,null);
            return;
        }
        Iterator<Map.Entry<BlockPos,Target>> it=selected.entrySet().iterator();
        while(it.hasNext()) {
            var entry=it.next();
            Target state=entry.getValue();
            if(loaded(world,entry.getKey()) && !obsidian(world,entry.getKey())) {
                if(++state.missingTicks>=6) it.remove();
            } else state.missingTicks=0;
        }
        if(!playing(client) || client.player.isUsingItem() || client.options.keyAttack.isDown()) {
            captured=false;
            brush=null;
            if(!client.options.keyAttack.isDown()) stopMining(client);
            report(client,null);
            return;
        }
        var host=Plugins.live();
        boolean instant=host.option(AddonClient.ID,"instant",0)!=0;
        int range=host.option(AddonClient.ID,"range",45);
        if(captured) {
            brushAt(aimed(client));
            report(client,null);
            return;
        }
        if(selected.isEmpty()) {
            stopMining(client);
            report(client,null);
            return;
        }

        BlockHitResult hit=null;
        var instantTargets=new ArrayList<BlockHitResult>(instant?INSTANT_BATCH:0);
        String blocked=null;
        for(var entry:selected.entrySet()) {
            BlockPos pos=entry.getKey();
            Target state=entry.getValue();
            if(!loaded(world,pos) || state.missingTicks!=0) continue;
            if(!inRange(client,pos,range)) {
                state.clearTicks=0;
                if(blocked==null) blocked="已选黑曜石超出挖掘距离";
                continue;
            }
            if(portalOrUnknownAround(world,pos)) {
                state.clearTicks=0;
                if(blocked==null) blocked="已选黑曜石旁仍有传送门或区块未加载";
                continue;
            }
            if(state.clearTicks<2) state.clearTicks++;
            if(state.clearTicks<2) continue;
            if(instant && state.tapped) {
                if(++state.settledTicks>=20) blocked="已单击，服务器尚未移除黑曜石";
                continue;
            }
            if(instantTargets.size()>=INSTANT_BATCH || !instant && hit!=null && !pos.equals(mining)) continue;
            var check=visibleFace(client,pos);
            if(check==null) {
                if(blocked==null) blocked="黑曜石被挡住，请靠近可见的一面";
            } else if(instant) instantTargets.add(check);
            else hit=check;
        }
        if(hit==null && instantTargets.isEmpty()) {
            stopMining(client);
            report(client,blocked);
            return;
        }
        int slot=findPickaxe(client);
        if(slot<0) {
            stopMining(client);
            report(client,"快捷栏里未找到镐子");
            return;
        }
        if(client.player.getInventory().getSelectedSlot()!=slot) {
            stopMining(client);
            client.player.getInventory().setSelectedSlot(slot);
            // The next vanilla game-mode tick synchronizes the held slot before the break.
            return;
        }
        if(instant) {
            stopMining(client);
            for(BlockHitResult ready:instantTargets) {
                instantMine(client,ready);
                Target state=selected.get(ready.getBlockPos());
                state.tapped=true;
                state.settledTicks=0;
            }
            swing(client);
            report(client,null);
            return;
        }
        ((PortalMiningDelayAccess)client.gameMode).momohub$setDestroyDelay(0);
        BlockPos target=hit.getBlockPos();
        boolean continuing=target.equals(mining) && slot==miningSlot;
        if(!continuing) {
            stopMining(client);
            boolean started=client.gameMode.startDestroyBlock(target,hit.getDirection());
            if(started) {
                mining=target;
                miningSlot=slot;
                swing(client);
                report(client,null);
            } else {
                report(client,"无法开始挖掘，请确认能手动挖掉该方块");
            }
        } else if(client.gameMode.continueDestroyBlock(target,hit.getDirection())) {
            swing(client);
            report(client,null);
        }
    }

    private static void instantMine(Minecraft client,BlockHitResult hit) {
        // Use distinct vanilla sequence numbers and leave the local block intact until the server updates it.
        var prediction=((PortalPredictionAccess)world).momohub$prediction();
        try(var pending=prediction.startPredicting()) {
            client.player.connection.send(new ServerboundPlayerActionPacket(START_DESTROY_BLOCK,
                hit.getBlockPos(),hit.getDirection(),pending.currentSequence()));
        }
        try(var pending=prediction.startPredicting()) {
            client.player.connection.send(new ServerboundPlayerActionPacket(STOP_DESTROY_BLOCK,
                hit.getBlockPos(),hit.getDirection(),pending.currentSequence()));
        }
    }

    private static BlockHitResult visibleFace(Minecraft client,BlockPos pos) {
        if(client.hitResult instanceof BlockHitResult aim && aim.getType()==HitResult.Type.BLOCK
            && aim.getBlockPos().equals(pos)) return aim;
        Vec3 eye=client.player.getEyePosition();
        Vec3 center=Vec3.atCenterOf(pos);
        BlockHitResult hit=trace(client,eye,center,pos);
        if(hit!=null) return hit;
        for(Direction face:Direction.values()) {
            Vec3 point=center.add(face.getStepX()*0.49,face.getStepY()*0.49,face.getStepZ()*0.49);
            hit=trace(client,eye,point,pos);
            if(hit!=null) return hit;
        }
        return null;
    }

    private static BlockHitResult trace(Minecraft client,Vec3 eye,Vec3 point,BlockPos pos) {
        var hit=world.clip(new ClipContext(eye,point,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,client.player));
        return hit.getType()==HitResult.Type.BLOCK && hit.getBlockPos().equals(pos)?hit:null;
    }

    private static void report(Minecraft client,String message) {
        if(!java.util.Objects.equals(waitReason,message)) {
            waitReason=message;
            waitTicks=0;
        }
        if(message!=null && ++waitTicks==30 && client.player!=null)
            client.gui.setOverlayMessage(Component.literal(message),false);
    }

    private static void swing(Minecraft client) {
        client.player.swing(InteractionHand.MAIN_HAND);
    }

    private static boolean enabled() {
        var host=Plugins.live();
        return host!=null && host.enabled(AddonClient.ID);
    }

    private static void syncContext(Minecraft client,boolean enabled) {
        if(client.level==world && active==enabled) return;
        if(client.level==world) stopMining(client);
        else { mining=null;miningSlot=-1; }
        world=client.level;
        active=enabled;
        captured=false;
        brush=null;
        selected.clear();
    }

    private static void stopMining(Minecraft client) {
        if(mining!=null && client.gameMode!=null && client.level==world) client.gameMode.stopDestroyBlock();
        mining=null;
        miningSlot=-1;
    }

    private static boolean inRange(Minecraft client,BlockPos pos,int rangeTenths) {
        double range=rangeTenths/10.0;
        Vec3 eye=client.player.getEyePosition();
        double dx=eye.x-Math.clamp(eye.x,pos.getX(),pos.getX()+1.0);
        double dy=eye.y-Math.clamp(eye.y,pos.getY(),pos.getY()+1.0);
        double dz=eye.z-Math.clamp(eye.z,pos.getZ(),pos.getZ()+1.0);
        return dx*dx+dy*dy+dz*dz<=range*range;
    }

    private static boolean loaded(ClientLevel level,BlockPos pos) {
        return level.hasChunk(pos.getX()>>4,pos.getZ()>>4);
    }

    private static boolean obsidian(ClientLevel level,BlockPos pos) {
        return level.getBlockState(pos).is(Blocks.OBSIDIAN);
    }

    private static boolean portalOrUnknownAround(ClientLevel level,BlockPos target) {
        for(Direction face:Direction.values())
            if(portalAt(level,target.relative(face),null)) return true;
        // A frame corner touches the portal diagonally, in the portal's own plane.
        for(int vertical : new int[]{-1,1}) for(int horizontal : new int[]{-1,1}) {
            if(portalAt(level,target.offset(horizontal,vertical,0),Direction.Axis.X)
                || portalAt(level,target.offset(0,vertical,horizontal),Direction.Axis.Z)) return true;
        }
        return false;
    }

    private static boolean portalAt(ClientLevel level,BlockPos pos,Direction.Axis axis) {
        if(!loaded(level,pos)) return true;
        var state=level.getBlockState(pos);
        return state.is(Blocks.NETHER_PORTAL) && (axis==null || state.getValue(NetherPortalBlock.AXIS)==axis);
    }

    private static int findPickaxe(Minecraft client) {
        for(int slot=0;slot<9;slot++) {
            ItemStack stack=client.player.getInventory().getItem(slot);
            if(isPickaxe(stack)) return slot;
        }
        return -1;
    }

    private static boolean isPickaxe(ItemStack stack) {
        return stack.is(ItemTags.PICKAXES) || stack.is(Items.WOODEN_PICKAXE) || stack.is(Items.STONE_PICKAXE)
            || stack.is(Items.IRON_PICKAXE) || stack.is(Items.GOLDEN_PICKAXE)
            || stack.is(Items.DIAMOND_PICKAXE) || stack.is(Items.NETHERITE_PICKAXE);
    }

}
