package dev.momohub;

import dev.momohub.trade.VillagerProfessionCatalog;
import dev.momohub.ui.Hub;
import dev.momohub.ui.LineEdit;
import dev.momohub.update.Updates;
import dev.momohub.vault.VaultOptions;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class InteractionTest {
    @Test void oldSettingsInheritReachAndKeepAutomationOptIn(@TempDir Path dir) throws Exception {
        var file=Files.writeString(dir.resolve("settings.json"),"""
            {"soul":{"place":17},"vault":{"refreshCooldownSeconds":604800},"enabled":["vault"]}
            """);
        var p=Preferences.load(file);
        assertTrue(p.soul.autoReach);
        assertEquals(17,p.soul.place);
        assertEquals(604800,p.vault.refreshCooldownSeconds);
        assertTrue(p.vault.renderTracking);
        assertFalse(p.vault.autoOpen || p.vault.quickShulker || p.vault.autoDrop);
        p.soul.autoReach=false;
        p.vault.autoOpen=p.vault.quickShulker=p.vault.autoDrop=true;
        p.vault.renderTracking=false;
        p.vault.openRange=8;
        p.vault.setTrashItems(List.of("bone","arrow"));
        p.vault.refreshCooldownSeconds=8_640_000;
        assertTrue(p.save());
        var saved=Preferences.load(file);
        assertFalse(saved.soul.autoReach);
        assertTrue(saved.vault.autoOpen && saved.vault.quickShulker && saved.vault.autoDrop);
        assertFalse(saved.vault.renderTracking);
        assertEquals(8,saved.vault.openRange);
        assertEquals(List.of("minecraft:bone","minecraft:arrow"),saved.vault.trashItems);
        assertEquals(8_640_000,saved.vault.refreshCooldownSeconds);
    }

    private final Preferences prefs=new Preferences();
    private final Hub view=new Hub(prefs,new Updates(null,null),()->fail("unexpected close"));
    private final BufferedImage image=new BufferedImage(560,371,BufferedImage.TYPE_INT_ARGB);
    private void paint() { view.paint(image); }
    private void click(int x,int y) {
        assertTrue(view.click(x,y,0),x+","+y);
        view.release(x,y,0);
        paint();
    }
    private void right(int x,int y) {
        assertTrue(view.click(x,y,1)); view.release(x,y,1); paint();
        assertTrue(view.contextOpen());
    }

    @Test void standaloneModifierDoesNotFireForShortcutsOrSpeedChange() {
        Chords keys=new Chords();
        var map=Map.of("hub","右Ctrl","vault","Ctrl+G");
        keys.press("左Ctrl",map); keys.release("左Ctrl",map);
        assertTrue(keys.drain().isEmpty());
        keys.press("右Ctrl",map);
        assertTrue(keys.drain().isEmpty());
        keys.release("右Ctrl",map);
        assertEquals(List.of("hub"),keys.drain());
        keys.press("右Ctrl",map);
        keys.press("G",map);
        keys.release("G",map); keys.release("右Ctrl",map);
        assertEquals(List.of("vault"),keys.drain());
        keys.press("右Ctrl",map); keys.cancelTap(); keys.release("右Ctrl",map);
        assertTrue(keys.drain().isEmpty());
    }

    @Test void chordWorksInEitherOrderAlongsideSingleKeys() {
        Chords keys=new Chords();
        var map=Map.of("trade","Z","vault","Z+X","soul.snap","Ctrl+F");
        assertEquals("Z+X",Chords.format(List.of("Z","X")));
        assertEquals("Ctrl+Z+X",Chords.format(List.of("Z","右Ctrl","X")));
        assertTrue(Chords.same("X+Z","Z+X"));
        keys.press("Z",map); keys.press("X",map); keys.press("X",map);
        keys.release("Z",map); keys.release("X",map);
        assertEquals(List.of("vault"),keys.drain());
        keys.press("X",map); keys.press("Z",map);
        keys.release("X",map); keys.release("Z",map);
        assertEquals(List.of("vault"),keys.drain());
        keys.press("Z",map); keys.release("Z",map);
        assertEquals(List.of("trade"),keys.drain());
        keys.press("左Ctrl",map); keys.press("F",map);
        assertTrue(keys.active("Ctrl+F"));
        keys.clear();
        assertFalse(keys.active("Ctrl+F"));
    }

    @Test void textSelectionUnicodeUndoAndRedo() {
        LineEdit input=new LineEdit();
        input.reset("猫🌸雪",false);
        input.move(-1,false,false);
        input.move(-1,true,false);
        assertEquals("🌸",input.selected());
        input.insert("风",10);
        assertEquals("猫风雪",input.text());
        input.undo(false); assertEquals("猫🌸雪",input.text());
        input.undo(true); assertEquals("猫风雪",input.text());
        input.point(10,false,s->s.length()*10);
        input.remove(true,false);
        assertEquals("猫雪",input.text());
        input.selectAll(); input.insert("Right Ctrl",5);
        assertEquals("Right",input.text());
    }

    @Test void numericInlineScrollBlurCancelAndResetOneRow() {
        paint(); click(585,312);
        prefs.trade.sneak=true;
        click(655,367);
        assertEquals("5",view.copy());
        view.type("7.5");
        click(180,245);
        assertEquals(7.5,prefs.trade.tradeRange);
        click(88,245);
        assertTrue(view.scroll(622,367,-1)); paint();
        assertEquals(7.0,prefs.trade.tradeRange);
        click(654,367); view.type("13"); view.escape(); paint();
        assertEquals(7,prefs.trade.tradeRange);
        right(217,363); click(254,381);
        assertEquals(5,prefs.trade.tradeRange);
        assertTrue(prefs.trade.sneak);
    }

    @Test void hidePersistsAndRestoresTheSameModule(@TempDir Path dir) throws Exception {
        var file=Files.writeString(dir.resolve("settings.json"),"""
            {"crossbow":{"amount":12},"enabled":["crossbow"],"favorites":["crossbow"],"shortcuts":{"crossbow":"H"}}
            """);
        var saved=Preferences.load(file);
        assertTrue(saved.hiddenModules.isEmpty());
        var home=new Hub(saved,new Updates(null,null),()->{});
        home.paint(image);
        assertTrue(home.click(525,405,1));
        home.paint(image);
        assertTrue(home.click(566,476,0));
        var reloaded=Preferences.load(file);
        assertEquals(Set.of("crossbow"),reloaded.hiddenModules);
        assertTrue(reloaded.active("crossbow"));
        assertEquals(12,reloaded.crossbow.amount);
        assertEquals("H",reloaded.shortcuts.get("crossbow"));
        assertTrue(reloaded.favorites.contains("crossbow"));
        assertEquals(Feature.ALL,reloaded.ordered());
        home=new Hub(reloaded,new Updates(null,null),()->{});
        home.paint(image);
        for(int category:new int[]{350,414}) {
            home.click(category,188,0);
            home.paint(image);
            assertFalse(home.click(150,269,1));
        }
        home.click(490,188,0);
        home.paint(image);
        assertTrue(home.click(150,269,1));
        home.paint(image);
        assertTrue(home.click(210,340,0));
        assertTrue(Preferences.load(file).hiddenModules.isEmpty());
        assertTrue(reloaded.active("crossbow"));
    }

    @Test void scrollAndDragAcrossRows() {
        paint();
        assertTrue(view.scroll(311,345,-0.5));
        assertTrue(view.scroll(311,345,-0.5));
        paint();
        click(714,551);
        assertTrue(prefs.active("beacon"));
        assertTrue(view.click(757,520,0));
        assertTrue(view.drag(757,250));
        assertTrue(view.release(757,250,0));
        paint();
        assertTrue(view.click(73,259,0));
        assertTrue(view.drag(520,551));
        assertTrue(view.scroll(520,551,-1));
        paint();
        assertTrue(view.release(520,551,0));
        assertEquals("beacon",prefs.ordered().getFirst().id());
        assertEquals("shulker",prefs.ordered().getLast().id());
    }

    @Test void rightClickResetsOnlyChosenModulePreservingLayoutAndStar() {
        prefs.crossbow.amount=12;
        prefs.shortcuts.put("crossbow","Z+X");
        prefs.shortcuts.put("hub","右Ctrl");
        prefs.favorites.add("crossbow");
        prefs.trade.sneak=true;
        prefs.toggle("crossbow");
        paint();
        right(525,405);
        click(775,250);
        assertEquals(12,prefs.crossbow.amount);
        right(525,405); click(562,425);
        assertEquals(64,prefs.crossbow.amount);
        assertFalse(prefs.active("crossbow"));
        assertTrue(prefs.favorites.contains("crossbow"));
        assertTrue(prefs.trade.sneak);
        assertEquals(Map.of("hub","右Ctrl"),prefs.shortcuts);
        click(515,405); click(654,367); view.type("32"); view.enter();
        assertEquals(32,prefs.crossbow.amount);
    }

    @Test void multiChoiceScrollAllNoneAndLastItem() {
        paint(); click(570,312); click(612,312);
        click(565,486);
        assertEquals(15,VillagerProfessionCatalog.builtinSelection(prefs.trade.villagerProfession).size());
        click(696,486);
        assertEquals(Set.of(),VillagerProfessionCatalog.builtinSelection(prefs.trade.villagerProfession));
        view.scroll(400,340,-100); paint(); click(423,431);
        assertEquals(Set.of(14),VillagerProfessionCatalog.builtinSelection(prefs.trade.villagerProfession));
        view.scroll(400,340,200); paint(); click(423,260);
        assertEquals(Set.of(0,14),VillagerProfessionCatalog.builtinSelection(prefs.trade.villagerProfession));
    }

    @Test void oldKeyDefaultsMigrateCustomItemsStayAndRangeIsExtended(@TempDir Path dir) throws Exception {
        Path json=dir.resolve("momohub.json");
        Files.writeString(json,"""
            {"vault":{"rangeBlocks":1632,"tracerItemId":"minecraft:ominous_trial_key"}}
            """);
        var p=Preferences.load(json);
        assertEquals(VaultOptions.DEFAULT_KEYS,p.vault.tracerItems);
        assertEquals(1632,p.vault.rangeBlocks);
        assertTrue(p.save());
        assertFalse(Files.readString(json).contains("tracerItemId"));
        Files.writeString(json,"""
            {"vault":{"tracerItemId":"compass"}}
            """);
        assertEquals(List.of("minecraft:compass"),Preferences.load(json).vault.tracerItems);
    }
}
