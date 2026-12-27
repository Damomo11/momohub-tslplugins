package dev.loottracker;

import dev.loottracker.Profile.Rule;
import dev.momohub.ui.TrackerPanel.Entry;
import java.util.*;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.DyeColor;

final class Catalog {
    static final Set<String> CONTAINERS=new LinkedHashSet<>();
    static {
        for(String block:List.of("chest","barrel","trapped_chest","shulker_box","hopper",
            "dispenser","dropper","crafter","furnace","blast_furnace","smoker","brewing_stand","chiseled_bookshelf"))
            CONTAINERS.add("minecraft:"+block);
        for(var color:DyeColor.values()) CONTAINERS.add("minecraft:"+color.getName()+"_shulker_box");
    }

    static List<Entry> entries(ClientLevel level,boolean containers) {
        List<Entry> result=new ArrayList<>();
        if(containers) {
            for(String id:CONTAINERS) {
                String group=id.endsWith("shulker_box")?"潜影盒":id.endsWith("chest") || id.endsWith("barrel")?"储物":"功能";
                result.add(new Entry(Rule.item(id),icon(id).getHoverName().getString(),group));
            }
        } else {
            level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).listElements().forEach(holder->{
                String key=holder.key().identifier().toString();
                result.add(new Entry(Rule.book(key),"附魔书 · "+holder.value().description().getString(),"附魔书"));
            });
            for(var item:BuiltInRegistries.ITEM) {
                if(item==Items.AIR) continue;
                String id=BuiltInRegistries.ITEM.getKey(item).toString();
                String group=!id.startsWith("minecraft:")?"模组":item instanceof BlockItem?"方块":"物品";
                result.add(new Entry(Rule.item(id),item.getDefaultInstance().getHoverName().getString(),group));
            }
        }
        return result;
    }

    static ItemStack icon(String id) {
        Identifier key=Identifier.tryParse(id);
        return key==null || id.isEmpty()?new ItemStack(Items.PAPER):
            BuiltInRegistries.ITEM.getOptional(key).orElse(Items.PAPER).getDefaultInstance();
    }

    static Rule custom(String input,String name) {
        String id=input.strip().toLowerCase(Locale.ROOT);
        if(!id.isEmpty()) {
            Identifier key=Identifier.tryParse(id);
            if(key==null || key.getPath().isEmpty() || key.toString().equals("minecraft:air"))
                throw new IllegalArgumentException("物品 ID 无效，例如 minecraft:diamond");
            id=key.toString();
        }
        return new Rule(id,name.strip(),"");
    }
}
