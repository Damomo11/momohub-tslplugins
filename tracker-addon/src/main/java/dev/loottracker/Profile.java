package dev.loottracker;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;

/** A draft belongs to a single MomoHub server binding. Only Save replaces the live profile. */
public final class Profile {
    public record Rule(String id,String name,String enchantment) {
        public Rule {
            Objects.requireNonNull(id);
            Objects.requireNonNull(name);
            Objects.requireNonNull(enchantment);
            if(id.isEmpty() && name.isBlank()) throw new IllegalArgumentException("请输入物品 ID 或名称");
        }
        public static Rule item(String id) { return new Rule(id,"",""); }
        public static Rule book(String enchantment) {
            return new Rule("minecraft:enchanted_book","",enchantment);
        }
        public boolean matches(String itemId,String displayName,Set<String> stored) {
            return (id.isEmpty() || id.equals(itemId)) && (name.isEmpty() || name.equals(displayName))
                && (enchantment.isEmpty() || stored.contains(enchantment));
        }
    }
    public final Set<Rule> items=new LinkedHashSet<>();
    public final Set<String> containers=new LinkedHashSet<>();
    public final Set<Rule> custom=new LinkedHashSet<>();
    public int range=192;

    public static Profile defaults() {
        var p=new Profile();
        p.items.add(Rule.book("minecraft:swift_sneak"));
        p.items.add(Rule.item("minecraft:disc_fragment_5"));
        p.containers.addAll(List.of("minecraft:chest","minecraft:barrel"));
        return p;
    }
    public Profile copy() {
        var p=new Profile();
        p.items.addAll(items);
        p.containers.addAll(containers);
        p.custom.addAll(custom);
        p.range=range;
        return p;
    }

    private static final Gson JSON=new GsonBuilder().setPrettyPrinting().create();
    public static Profile load(Path file) throws IOException {
        if(!Files.exists(file)) return defaults();
        try {
            var p=JSON.fromJson(Files.readString(file),Profile.class);
            if(p.items.contains(null) || p.containers.contains(null) || p.custom.contains(null))
                throw new IllegalArgumentException();
            p.range=Math.clamp(p.range,16,512);
            return p;
        } catch(RuntimeException badData) {
            throw new IOException("无法读取寻物设置",badData);
        }
    }
    public void save(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        Path temp=Files.createTempFile(file.getParent(),"loot-",".tmp");
        try {
            Files.writeString(temp,JSON.toJson(this));
            Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
