package dev.loottracker;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

final class Tracker {
    private static final int MAX_PENDING=16, PER_TICK=2, TIMEOUT=80;
    private static final Map<BlockPos,Target> loaded=new HashMap<>();
    private static final Map<BlockPos,Target> pending=new HashMap<>();
    private static final Map<BlockPos,List<ItemStack>> hits=new HashMap<>();
    private static final Queue<Target> queue=new ArrayDeque<>();
    private static ClientLevel world;
    private static Profile profile;
    private static int tick,deadline,channel,failures;
    private static boolean ready;
    private static String status="未启用";

    private static final class Target {
        final BlockEntity entity;
        final BlockPos pos;
        final String block;
        int due;
        boolean unopened;
        Target(BlockEntity entity,String block) {
            this.entity=entity;
            this.pos=entity.getBlockPos();
            this.block=block;
        }
        double distance(Vec3 eye) {
            double x=pos.getX()+0.5-eye.x, z=pos.getZ()+0.5-eye.z;
            return x*x+z*z;
        }
        boolean inRange(Vec3 eye) { return distance(eye)<=profile.range*profile.range; }
    }

    private static void world(ClientLevel level) {
        if(world==level) return;
        world=level;
        loaded.clear();
        reset(null);
    }

    static void load(BlockEntity entity,ClientLevel level) {
        String block=BuiltInRegistries.BLOCK.getKey(entity.getBlockState().getBlock()).toString();
        if(!Catalog.CONTAINERS.contains(block)) return;
        world(level);
        BlockPos pos=entity.getBlockPos();
        loaded.put(pos,new Target(entity,block));
        pending.remove(pos);
        hits.remove(pos);
    }

    static void unload(BlockEntity entity,ClientLevel level) {
        BlockPos pos=entity.getBlockPos();
        Target target=loaded.get(pos);
        if(level!=world || target==null || target.entity!=entity) return;
        loaded.remove(pos);
        pending.remove(pos);
        hits.remove(pos);
    }

    private static void reset(Profile next) {
        Servux.close();
        profile=next;
        ready=false;
        channel=failures=deadline=0;
        queue.clear();
        pending.clear();
        hits.clear();
        loaded.values().forEach(t->{t.due=0;t.unopened=false;});
        status=next==null?"未启用":"等待 Servux";
    }

    private static void connect() {
        Servux.close();
        ready=false;
        queue.clear();
        pending.clear();
        failures=0;
        while(channel<2) {
            var id=channel++==0?Servux.LITE:Servux.ENTITY;
            if(Servux.start(id)) {
                status="连接 Servux";
                deadline=tick+65;
                return;
            }
        }
        channel=0;
        deadline=tick+300;
        hits.clear();
        status="Servux 不可用";
    }

    static void tick(Minecraft client,Profile next) {
        world(client.level);
        tick++;
        if(client.player==null || world==null) next=null;
        if(profile!=next) reset(next);
        if(profile==null) return;
        if(profile.items.isEmpty() || profile.containers.isEmpty()) {
            status="未选择目标";
            return;
        }
        if(!ready) {
            if(tick>=deadline) connect();
            return;
        }
        for(var it=pending.values().iterator();it.hasNext();) {
            var t=it.next();
            if(tick<t.due) continue;
            it.remove();
            hits.remove(t.pos);
            t.due=tick+100;
            failures++;
        }
        if(failures>=4) { connect(); return; }
        var eye=client.player.position();
        if(tick%10==0) {
            hits.keySet().removeIf(pos->!loaded.get(pos).inRange(eye));
            queue.clear();
            // Newly loaded containers precede periodic refreshes, nearest first.
            loaded.values().stream().filter(t->t.due<=tick && !pending.containsKey(t.pos)
                    && profile.containers.contains(t.block) && t.inRange(eye))
                .sorted(Comparator.comparingInt((Target t)->t.due==0?0:1)
                    .thenComparingDouble(t->t.distance(eye)))
                .forEach(queue::add);
        }
        for(int i=0;i<PER_TICK && pending.size()<MAX_PENDING && !queue.isEmpty();) {
            Target t=queue.remove();
            if(loaded.get(t.pos)!=t || t.entity.isRemoved() || !t.inRange(eye)) continue;
            t.due=tick+TIMEOUT;
            pending.put(t.pos,t);
            if(!Servux.request(t.pos)) { connect(); return; }
            i++;
        }
    }

    static String status() { return ready?"Servux 已连接  ·  命中 "+hits.size():status; }

    static int unopened() {
        if(!ready) return 0;
        var player=Minecraft.getInstance().player;
        if(player==null) return 0;
        return (int)loaded.values().stream().filter(t->t.unopened && t.inRange(player.position())).count();
    }

    static void reply(int kind,BlockPos pos,CompoundTag tag) {
        if(world==null || profile==null || world!=Minecraft.getInstance().level) return;
        if(kind==1) { ready=true; return; }
        if(kind!=5 || pos==null) return;
        Target t=pending.remove(pos);
        if(t==null || t!=loaded.get(pos) || t.entity.isRemoved()) return;
        hits.remove(pos);
        t.due=tick+200;
        t.unopened=tag!=null && tag.contains("LootTable") && !tag.contains("Items");
        if(tag==null) { failures++; return; }
        failures=0;
        if(!(tag.get("Items") instanceof ListTag list) || list.size()>256) return;
        var found=matches(profile,world.registryAccess(),list);
        if(!found.isEmpty()) {
            hits.put(pos,found);
            t.due=tick+100;
        }
    }

    static List<ItemStack> matches(Profile filter,HolderLookup.Provider registry,ListTag items) {
        var ops=registry.createSerializationContext(NbtOps.INSTANCE);
        var icons=new LinkedHashMap<String,ItemStack>();
        for(Tag value:items) {
            if(!(value instanceof CompoundTag raw)) continue;
            String id=raw.getStringOr("id","");
            if(id.isEmpty() || raw.getIntOr("count",1)<=0 || icons.containsKey(id)) continue;
            if(filter.items.stream().noneMatch(rule->rule.id().isEmpty() || rule.id().equals(id))) continue;
            try {
                var stack=ItemStack.CODEC.parse(ops,value).result().orElse(ItemStack.EMPTY);
                var stored=stack.get(DataComponents.STORED_ENCHANTMENTS);
                Set<String> keys=new HashSet<>();
                if(stored!=null) for(var key:stored.keySet())
                    key.unwrapKey().ifPresent(k->keys.add(k.identifier().toString()));
                String name=stack.isEmpty()?"":stack.getHoverName().getString();
                if(filter.items.stream().anyMatch(rule->rule.matches(id,name,keys)))
                    icons.put(id,stack.isEmpty()?Catalog.icon(id):stack);
            } catch(RuntimeException invalid) { /* A malformed slot must not hide other matches. */ }
        }
        return List.copyOf(icons.values());
    }

    static void render(GuiGraphicsExtractor g,Minecraft client) {
        if(world!=client.level || client.player==null || profile==null || client.options.hideGui
            || client.screen!=null || hits.isEmpty()) return;
        Markers.draw(g,client,hits);
    }
}
