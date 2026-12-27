package dev.loottracker;

import dev.loottracker.Profile.Rule;
import dev.momohub.ui.TrackerPanel;
import dev.momohub.ui.TrackerPanel.Entry;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class TrackerTest {
    @Test void swiftSneakIsSpecificToStoredBookEnchantments() {
        var swift=Rule.book("minecraft:swift_sneak");
        var enchantments=Set.of("minecraft:mending","minecraft:swift_sneak");
        assertTrue(swift.matches("minecraft:enchanted_book","",enchantments));
        assertFalse(swift.matches("minecraft:enchanted_book","",Set.of("minecraft:mending")));
        assertFalse(swift.matches("minecraft:diamond_leggings","",enchantments));
        assertTrue(Rule.item("minecraft:enchanted_book").matches("minecraft:enchanted_book","",Set.of()));
    }

    @Test void customFiltersAreConjunctiveAndExact() {
        var r=Catalog.custom("  PAPER ","兑换券");
        assertTrue(r.matches("minecraft:paper","兑换券",Set.of()));
        assertFalse(r.matches("minecraft:paper","兑换券2",Set.of()));
        assertFalse(r.matches("minecraft:book","兑换券",Set.of()));
        assertTrue(Catalog.custom("","兑换券").matches("minecraft:book","兑换券",Set.of()));
        assertTrue(Catalog.custom("server:relic","").matches("server:relic","遗物",Set.of()));
        assertThrows(IllegalArgumentException.class,()->Catalog.custom(""," "));
        assertThrows(IllegalArgumentException.class,()->Catalog.custom("bad id",""));
    }

    @Test void profilesPersistAndEmptySelectionsStayEmpty(@TempDir Path dir) throws Exception {
        var file=dir.resolve("a.json");
        var base=Profile.load(file);
        var draft=base.copy();
        draft.containers.clear();
        draft.items.clear();
        draft.custom.add(new Rule("","失落手稿",""));
        draft.range=320;
        draft.save(file);
        var read=Profile.load(file);
        assertTrue(read.items.isEmpty());
        assertTrue(read.containers.isEmpty());
        assertEquals(draft.custom,read.custom);
        assertEquals(320,read.range);
        assertEquals(2,base.items.size());
        assertEquals(base.containers,Profile.load(dir.resolve("b.json")).containers);
        Files.writeString(file,"{");
        assertThrows(java.io.IOException.class,()->Profile.load(file));
    }

    @Test void pickerSearchAddRemoveAndCustomRules() {
        var p=Profile.defaults();
        var book=Rule.book("minecraft:mending");
        var panel=new TrackerPanel(p,List.of(new Entry(Rule.item("minecraft:paper"),"纸","物品"),
            new Entry(book,"附魔书 · 经验修补","附魔书")),
            List.of(new Entry(Rule.item("minecraft:hopper"),"漏斗","功能")),
            Catalog::custom,()->{},()->{});
        var canvas=new BufferedImage(1060,682,BufferedImage.TYPE_INT_ARGB);
        panel.paint(canvas);
        panel.click(100,126);
        panel.focus().insert("mending",100);
        panel.edited();
        panel.paint(canvas);
        panel.click(225,265);
        assertTrue(p.items.contains(book));
        panel.paint(canvas);
        panel.click(825,362);
        assertFalse(p.items.contains(book));
        panel.paint(canvas);
        panel.click(693,175);
        panel.focus().insert("paper",100);
        panel.nextField();
        panel.focus().insert("兑换券",100);
        panel.enter();
        assertTrue(p.items.contains(Catalog.custom("paper","兑换券")));
        panel.paint(canvas);
        panel.click(452,59);
        panel.paint(canvas);
        panel.click(215,265);
        assertTrue(p.containers.contains("minecraft:hopper"));
        assertEquals(3,p.items.size());
    }
}
