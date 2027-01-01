package dev.momohub;

import dev.momohub.ui.Hub;
import dev.momohub.ui.ConfigForm;
import dev.momohub.players.PlayerOptions.Detail;
import dev.momohub.players.PlayerOptions.Slot;
import dev.momohub.trade.TradeOptions;
import dev.momohub.vault.VaultColors;
import dev.momohub.vault.VaultOptions;
import dev.momohub.update.Updates;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import net.minecraft.client.input.KeyEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class HubTest {
    private final Preferences prefs=new Preferences();
    private boolean closed;
    private final java.util.List<String> copied=new java.util.ArrayList<>();
    private final Hub hub=new Hub(prefs,new Updates(null,null),()->closed=true,copied::add);
    private final BufferedImage canvas=new BufferedImage(560,371,BufferedImage.TYPE_INT_ARGB);
    private void paint() { hub.paint(canvas); }
    private void click(int x,int y) { assertTrue(hub.click(x,y,0),x+","+y); hub.release(x,y,0); paint(); }

    @Test void oldSnowPreferenceIsRetired(@TempDir Path dir) throws Exception {
        Path config=Files.writeString(dir.resolve("momohub.json"),"{\"feedback\":false,\"snowfall\":false}");
        var p=Preferences.load(config);
        var view=new Hub(p,new Updates(null,null),()->{});
        view.paint(canvas);
        assertTrue(view.snowVisible());
        assertFalse(view.needsPaint());
        assertTrue(p.save());
        assertFalse(Files.readString(config).contains("snowfall"));
        assertFalse(p.feedback);
    }

    private void drag(int x,int y,int endX,int endY) {
        assertTrue(hub.click(x,y,0));
        assertTrue(hub.drag(endX,endY));
        paint();
        assertTrue(hub.release(endX,endY,0));
        paint();
    }

    @Test void dragAcrossColumnsPersistsAndResetPreservesBindings(@TempDir Path dir) {
        Path config=dir.resolve("momohub.json");
        var p=Preferences.load(config);
        p.shortcuts.put("shulker","Ctrl+G");
        p.favorites.add("shulker");
        p.toggle("shulker");
        var view=new Hub(p,new Updates(null,null),()->{});
        view.paint(canvas);
        assertTrue(view.click(74,269,0));
        assertTrue(view.drag(518,478));
        view.paint(canvas);
        assertEquals(Feature.ALL,p.ordered());
        assertTrue(view.release(518,478,0));
        view.paint(canvas);
        var saved=Preferences.load(config);
        assertEquals("soul",saved.ordered().getFirst().id());
        assertEquals("shulker",saved.ordered().get(7).id());
        assertEquals("store",saved.ordered().get(8).id());
        assertEquals("beacon",saved.ordered().getLast().id());
        assertEquals("Ctrl+G",saved.shortcuts.get("shulker"));
        assertTrue(saved.enabled.contains("shulker") && saved.favorites.contains("shulker"));
        view.click(661,113,0);
        view.paint(canvas);
        view.click(665,544,0);
        var restored=Preferences.load(config);
        assertEquals(Feature.ALL,restored.ordered());
        assertEquals(saved.shortcuts,restored.shortcuts);
        assertEquals(saved.enabled,restored.enabled);
    }

    @Test void onlySixDotsStartDragging() {
        paint();
        hub.move(73,405);
        assertTrue(hub.overGrip());
        click(73,405);
        hub.move(73,375);
        assertFalse(hub.overGrip());
        hub.move(180,405);
        assertTrue(hub.click(180,405,0));
        assertFalse(hub.overGrip());
        assertFalse(hub.holding());
        assertFalse(hub.drag(518,478));
        hub.release(518,478,0);
        paint();
        click(674,312);
        assertFalse(hub.snowVisible());
        assertEquals(Feature.ALL,prefs.ordered());
    }

    @Test void filteredSwapLeavesHiddenPositionsAlone() {
        paint();
        click(162,188);
        drag(74,269,510,354);
        var expected=new java.util.ArrayList<>(Feature.ALL);
        java.util.Collections.swap(expected,1,6);
        assertEquals(expected,prefs.ordered());
        click(84,188);
        click(706,269);
        assertTrue(prefs.enabled.contains("reply"));
    }

    @Test void cancelAndDropOutsideLeaveOrderIntact() {
        paint();
        drag(74,269,895,527);
        assertEquals(Feature.ALL,prefs.ordered());
        hub.click(74,269,0);
        hub.drag(535,269);
        hub.escape();
        assertFalse(hub.holding());
        assertFalse(hub.release(535,269,0));
        assertFalse(closed);
        assertEquals(Feature.ALL,prefs.ordered());
        paint();
        click(360,269);
        assertTrue(prefs.enabled.contains("shulker"));
    }

    @Test void shulkerNameTogglesDirectlyAndControlsDoNotDrag() {
        paint();
        hub.move(146,269);
        assertTrue(hub.click(146,269,0));
        assertFalse(hub.overGrip());
        assertFalse(hub.holding());
        assertFalse(hub.drag(149,271));
        hub.release(149,271,0);
        paint();
        assertTrue(prefs.enabled.contains("shulker"));
        assertTrue(hub.snowVisible());
        click(146,269);
        assertFalse(prefs.enabled.contains("shulker"));
        assertTrue(Feature.SHULKER.matches("快捷潜影盒优化"));
        assertTrue(Feature.SHULKER.matches("qyh"));
        assertTrue(Feature.SHULKER.matches("潜影盒兼容"));
        assertFalse(Feature.SHULKER.preview());
        click(270,269);
        assertTrue(hub.recording());
        assertFalse(hub.drag(500,269));
        assertEquals(Feature.ALL,prefs.ordered());
    }

    @Test void oldOrPartialOrderKeepsEveryAvailableModule(@TempDir Path dir) throws Exception {
        Path file=dir.resolve("settings.json");
        Files.writeString(file,"{\"order\":[\"soul\",\"soul\",\"old\"],\"scale\":85}");
        var recovered=Preferences.load(file);
        assertEquals(85,recovered.scale);
        assertEquals(12,recovered.ordered().size());
        assertEquals("soul",recovered.ordered().getFirst().id());
        assertTrue(recovered.ordered().containsAll(Feature.ALL));
        Files.writeString(file,"{\"favorites\":[\"trade\"]}");
        assertEquals(Feature.ALL,Preferences.load(file).ordered());
    }

    private static class TestCamera implements dev.momohub.soul.SoulEngine {
        boolean active;
        public boolean active() { return active; }
        public void toggle() { active=!active; }
        public void configure(dev.momohub.soul.SoulOptions o,Runnable save) {}
        public void input(boolean snap,boolean home,boolean walk) {}
        public void disconnect() { active=false; }
    }

    @Test void featureSwitchesAndBindingsAreIndependent() {
        prefs.camera=new TestCamera();
        prefs.soulUnavailable=null;
        paint();
        assertFalse(hub.needsPaint());
        assertTrue(prefs.shortcuts.isEmpty());
        assertTrue(prefs.enabled.isEmpty());
        assertEquals(12,Feature.ALL.size());
        for(int i=0;i<Feature.ALL.size();i++) {
            String id=Feature.ALL.get(i).id();
            if(i>=10 && i%2==0) {
                assertTrue(hub.scroll(400,350,-1));
                paint();
            }
            int x=(i%2)*354, y=259+Math.min(4,i/2)*73;
            click(x+360,y);
            assertTrue(prefs.active(id));
            click(x+272,y);
            assertTrue(hub.recording());
            hub.capture("Ctrl+Shift+"+(i+1));
            paint();
            assertEquals("Ctrl+Shift+"+(i+1),prefs.shortcuts.get(id));
            click(x+177,y-15);
            if(id.equals("shulker")) {
                assertFalse(prefs.enabled.contains(id));
                click(x+272,y);
                hub.capture("reset"); paint();
                assertFalse(prefs.shortcuts.containsKey(id));
                continue;
            }
            click(706,185);
            assertFalse(prefs.active(id));
            hub.arrow(-1);
            paint();
            click(575,312);
            assertTrue(hub.recording());
            hub.capture("reset"); paint();
            assertFalse(prefs.shortcuts.containsKey(id));
            hub.escape(); paint();
            assertFalse(closed);
        }
        hub.escape();
        assertTrue(closed);
    }

    @Test void hotkeysResetCancelConflict() {
        paint();
        click(670,113);
        click(560,272);
        hub.capture(null);
        assertTrue(hub.recording());
        hub.capture("Ctrl+Alt+M"); paint();
        click(435,112);
        click(270,269);
        hub.capture("Ctrl+Alt+M"); paint();
        assertTrue(hub.recording());
        assertEquals("Ctrl+Alt+M",prefs.shortcuts.get("hub"));
        hub.capture("G"); paint();
        assertEquals("G",prefs.shortcuts.get("shulker"));
        click(270,269);
        hub.escape(); paint();
        assertEquals("G",prefs.shortcuts.get("shulker"));
        click(270,269);
        hub.capture("reset"); paint();
        click(670,113); click(698,272);
        assertTrue(prefs.shortcuts.isEmpty());
    }

    @Test void scaleSizesAndFeedback() {
        paint();
        click(670,113);
        click(670,408); hub.type("95"); hub.enter(); paint();
        assertEquals(95,prefs.scale);
        click(708,340);
        assertFalse(prefs.feedback);
        click(620,476); click(404,346);
        assertEquals(2,prefs.size);
        click(435,113);
        click(354,478);
        assertTrue(prefs.enabled.contains("reply"));
    }

    @Test void bindingChangesOnlySelectedEntry() {
        int[] calls={0};
        hub.bind("carpet",()->calls[0]++);
        assertThrows(IllegalArgumentException.class,()->hub.bind("unknown",()->{}));
        assertThrows(IllegalStateException.class,()->hub.bind("carpet",()->{}));
        paint();
        click(502,269);
        assertEquals(1,calls[0]);
        assertTrue(hub.click(164,256,1)); paint();
        assertTrue(hub.contextOpen()); assertTrue(prefs.favorites.isEmpty());
        hub.escape(); paint(); click(312,269);
        assertTrue(prefs.favorites.contains("shulker"));
    }

    @Test void arrowsWrapToBindingsAndSearchOpensSwitchOnlyModule() {
        paint();
        click(583,405);
        hub.arrow(-1);
        paint();
        click(575,312);
        hub.capture("Ctrl+X");
        assertEquals("Ctrl+X",prefs.shortcuts.get("crossbow"));
        hub.escape();
        hub.search();
        hub.type("kjqyhyh"); paint();
        hub.enter(); paint();
        assertTrue(prefs.enabled.contains("shulker"));
        assertTrue(hub.snowVisible());
    }

    @Test void carpetEditsSecondsWithoutSavingRunState(@TempDir Path dir) throws Exception {
        Path file=dir.resolve("momohub.json");
        Files.writeString(file,"{\"enabled\":[\"carpet\",\"shulker\"]}");
        var p=Preferences.load(file);
        var view=new Hub(p,new Updates(null,null),()->{});
        view.paint(canvas);
        var values=dev.momohub.carpet.CarpetOptions.Value.values();
        assertEquals(2,p.carpet.get(values[0]));
        assertEquals(4,p.carpet.get(values[1]));
        assertFalse(p.carpetActive);
        assertTrue(p.carpet.nameMaps);
        assertTrue(p.active("shulker"));
        for(int[] xy:new int[][]{{510,269},{318,245},{674,312}}) {
            assertTrue(view.click(xy[0],xy[1],0));
            view.release(xy[0],xy[1],0);
            view.paint(canvas);
        }
        view.type("0.65");
        view.enter();
        view.paint(canvas);
        assertEquals(13,p.carpet.get(dev.momohub.carpet.CarpetOptions.Value.ACTION));
        assertTrue(view.click(707,185,0));
        assertTrue(p.carpetActive);
        var saved=Preferences.load(file);
        assertFalse(saved.carpetActive);
        assertTrue(saved.shortcuts.isEmpty());
        assertEquals(13,saved.carpet.get(dev.momohub.carpet.CarpetOptions.Value.ACTION));
    }

    @Test void reusableListAndMultipleChoiceEditorsKeepChangesAcrossPages() {
        prefs.tradeOptions().customProfessions="甲,乙,丙,丁";
        paint();
        click(583,312); click(318,245); click(614,312);
        hub.type("戊"); hub.enter(); paint();
        assertEquals("戊",TradeOptions.list(prefs.trade.customProfessions).getLast());
        click(650,257);
        assertEquals(java.util.List.of("甲","乙","丙","戊","丁"),TradeOptions.list(prefs.trade.customProfessions));
        hub.escape(); paint();
        click(100,245); click(612,312);
        click(404,260); assertTrue(hub.scroll(410,310,-5)); paint(); click(404,260);
        assertEquals(java.util.Set.of(0,5),dev.momohub.trade.VillagerProfessionCatalog.builtinSelection(prefs.trade.villagerProfession));
        hub.escape(); paint();
        assertFalse(closed);
    }

    @Test void cameraReadsReachByDefaultAndKeepsManualValues() {
        paint();
        click(546,478);
        click(318,245);
        var o=prefs.soulOptions();
        assertTrue(o.autoReach);
        click(674,367);
        hub.type("6.5");
        hub.enter();
        paint();
        assertEquals(13,o.place);
        assertFalse(o.autoReach);
        click(674,312);
        assertTrue(o.autoReach);
        assertEquals(13,o.place);
        click(674,532);
        assertTrue(o.autoRaiseReach);
        assertFalse(o.autoReach);
        click(674,312);
        assertFalse(o.autoRaiseReach);
    }

    @Test void vaultAutomationForm() {
        paint();
        click(229,405);
        click(674,532);
        assertFalse(prefs.vaultOptions().renderTracking);
        click(488,245);
        click(674,312);
        click(674,367);
        hub.type("8");
        hub.enter();
        paint();
        click(674,422);
        click(674,477);
        click(674,532);
        var o=prefs.vaultOptions();
        assertTrue(o.trashItems.isEmpty());
        click(340,239); // expand 战利品类
        click(340,359); // 骨头
        assertTrue(o.autoOpen && o.quickShulker && o.autoDrop);
        assertFalse(o.renderTracking);
        assertEquals(8,o.openRange);
        assertEquals(java.util.List.of("minecraft:bone"),o.trashItems);
    }

    @Test void vaultTrashGroupsToggleIndependentlyAndScroll() {
        paint();
        click(229,405); click(488,245); click(674,532);
        var o=prefs.vaultOptions();
        assertEquals(3,hub.itemIcons().size());
        click(741,279); // collapsed 方块类
        assertEquals(86,o.trashItems.size());
        click(340,279);
        click(741,319); // remove 凝灰岩系
        assertEquals(72,o.trashItems.size());
        click(340,359); // expand 铜系
        click(340,399); // expand 铜块
        click(340,439);
        assertEquals(71,o.trashItems.size());
        assertFalse(o.trashItems.contains("minecraft:copper_block"));
        assertTrue(o.trashItems.contains("minecraft:waxed_oxidized_copper"));
        assertTrue(hub.scroll(340,439,-4));
        paint();
        assertEquals("minecraft:copper_block",hub.itemIcons().getFirst().id());
        click(741,199); // partial becomes full
        assertEquals(72,o.trashItems.size());
        click(586,121);
        assertEquals(dev.momohub.vault.VaultTrash.ROOT.ids(),o.trashItems);
        click(701,121);
        assertTrue(o.trashItems.isEmpty());
        hub.escape(); paint();
        assertTrue(hub.itemIcons().isEmpty());
    }

    @Test void vaultSearchFindsCollapsedItemsAndBulkChangesOnlyMatches() {
        paint();
        click(229,405); click(488,245); click(674,532);
        var o=prefs.vaultOptions();
        click(348,156);
        hub.type("  TIEKUAI  "); paint();
        assertEquals(1,hub.itemIcons().size());
        click(340,199);
        assertEquals(java.util.List.of("minecraft:iron_block"),o.trashItems);
        hub.search(); hub.type("wlqzta"); paint();
        assertEquals("minecraft:flow_banner_pattern",hub.itemIcons().getFirst().id());
        hub.search(); hub.type("涡流"); paint();
        assertEquals(2,hub.itemIcons().size());
        click(586,121);
        assertEquals(3,o.trashItems.size());
        click(701,121);
        assertEquals(java.util.List.of("minecraft:iron_block"),o.trashItems);
        hub.search(); hub.type("绿块"); paint();
        assertEquals("minecraft:emerald_block",hub.itemIcons().getFirst().id());
        hub.search(); hub.type("GOLDEN_CARROT"); paint();
        assertEquals("minecraft:golden_carrot",hub.itemIcons().getFirst().id());
        hub.search(); hub.type("no-such-item"); paint();
        assertTrue(hub.itemIcons().isEmpty());
        click(683,156);
        assertEquals(3,hub.itemIcons().size());
        hub.escape(); paint();
        assertFalse(hub.typing());
    }

    @Test void cameraUsesRealStateAndAuxiliaryHotkeys() {
        paint();
        click(707,478);
        assertFalse(prefs.active("soul"));
        var camera=new TestCamera();
        prefs.camera=camera;
        prefs.soulUnavailable=null;
        assertTrue(hub.needsPaint());
        paint();
        click(706,185);
        assertTrue(camera.active);
        assertFalse(prefs.enabled.contains("soul"));
        camera.disconnect();
        assertTrue(hub.needsPaint());
        paint();
        click(642,245); click(575,477); hub.capture("Ctrl+F4"); paint();
        assertEquals("Ctrl+F4",prefs.shortcuts.get("soul.snap"));
        click(698,477);
        assertFalse(prefs.shortcuts.containsKey("soul.snap"));
    }

    @Test void replyEditorSupportsCommandsOrderingAndDeletion() {
        paint(); click(137,478);
        var rules=prefs.replyOptions().rules;
        assertEquals(1,rules.size());
        assertEquals("example",rules.getFirst().name);
        click(610,532);
        assertEquals("hello Alex",hub.inputText());
        hub.type("hello Steve");
        assertEquals("hello Steve",hub.inputText());
        hub.escape(); paint();
        click(556,312);
        assertEquals(2,rules.size());
        click(560,367); hub.selectAll(); hub.type("组队"); hub.enter(); paint();
        click(490,312);
        assertEquals("组队",rules.getFirst().name);
        click(680,422);
        assertFalse(rules.getFirst().enabled);
        click(680,422);
        assertTrue(rules.getFirst().enabled);
        click(560,477); hub.type("["); hub.enter(); paint();
        assertTrue(hub.typing());
        hub.selectAll(); hub.type("^/team (.+)$"); hub.enter(); paint();
        assertEquals("^/team (.+)$",rules.getFirst().regex);
        click(380,532); hub.type("/join $1"); hub.enter(); paint();
        assertEquals(java.util.List.of("/join $1"),rules.getFirst().replies);
        hub.escape(); paint();
        click(610,532);
        assertEquals("",hub.inputText());
        hub.type("/team Alex"); paint();
        assertTrue(hub.typing());
        hub.escape(); paint();
        click(666,312);
        assertEquals(2,rules.size());
        click(666,312);
        assertEquals(1,rules.size());
        assertEquals("example",rules.getFirst().name);
        click(666,312); click(666,312);
        assertTrue(rules.isEmpty());
        click(556,312);
        assertEquals(1,rules.size());
        assertEquals("example",rules.getFirst().name);
    }

    @Test void settingsCopyProjectAndIssueLinks() {
        prefs.automatic=true;
        paint(); click(671,112);
        click(523,190);
        click(210,190);
        click(671,190);
        String project="https://github.com/"+BuildInfo.CURRENT.repository();
        assertEquals(java.util.List.of(project,project+"/issues/new?template=bug_report.yml"),copied);
        click(660,417);
        assertFalse(prefs.automatic);
    }

    @Test void resettingOneRuleControlLeavesItsNeighborAlone() {
        paint(); click(137,478);
        var rule=prefs.replyOptions().rules.getFirst();
        click(680,422);
        assertTrue(hub.click(680,422,1)); paint(); click(650,442);
        assertTrue(rule.enabled);
        assertEquals(dev.momohub.reply.RuleMatchMode.MESSAGE,rule.matchMode);
        click(680,422);
        assertTrue(hub.click(320,422,1)); paint(); click(370,442);
        assertFalse(rule.enabled);
        assertEquals(dev.momohub.reply.RuleMatchMode.BUTTON_COMMAND,rule.matchMode);
        assertFalse(hub.click(610,532,1));
        assertTrue(hub.click(320,532,1)); paint(); click(370,552);
        assertEquals(java.util.List.of("hi $1"),rule.replies);
        click(370,552);
        assertTrue(rule.replies.isEmpty());
        assertFalse(rule.regex.isEmpty());
    }

    @Test void playerDisplayCanHideOnlySelectedSlotsAndShowOnlySelectedDetails() {
        paint();
        click(520,551);
        click(706,185);
        assertTrue(prefs.active("players"));
        var o=prefs.players;
        assertFalse(o.hideId);
        assertTrue(o.hidden.isEmpty());
        assertFalse(o.showDetails(false));
        assertTrue(o.showDetails(true));
        click(674,312);
        click(610,367);
        click(400,260);
        hub.scroll(400,260,-1);
        paint();
        click(400,432);
        click(752,193);
        assertTrue(o.hideId);
        assertEquals(java.util.Set.of(Slot.HEAD, Slot.MAIN_HAND),o.hidden);
        assertTrue(o.hideHand(true));
        assertFalse(o.hideHand(false));
        click(674,422);
        assertFalse(o.showDetails(true));
        assertTrue(o.hideId && o.hideHand(true));
        click(674,422);
        assertTrue(o.showDetails(true));
        click(211,245);
        assertFalse(o.details.contains(Detail.DISTANCE));
        click(674,422);
        click(674,477);
        click(610,367);
        click(688,489);
        assertFalse(o.showDetails(true));
        click(400,260);
        click(400,389);
        assertEquals(java.util.Set.of(Detail.HEALTH, Detail.DISTANCE),o.details);
        click(400,389);
        click(752,193);
        click(674,422);
        assertEquals(java.util.Set.of(Detail.HEALTH, Detail.ARMOR),o.details);
        click(610,312);
        click(400,303);
        assertTrue(o.showDetails(false));
        click(318,245);
        click(575,312);
        hub.capture("H");
        assertEquals(java.util.Map.of("players","H"),prefs.shortcuts);
        assertFalse(prefs.toggle("players"));
        assertTrue(prefs.toggle("players"));
        assertTrue(o.showAll && o.hideId && o.hideHand(true));
    }

    @Test void playerTagSizeCanBeAdjustedSavedAndReset(@TempDir Path dir) throws Exception {
        paint();
        click(520,551);
        var o=prefs.players;
        assertEquals(100,o.labelScale);
        drag(510,477,451,477);
        assertEquals(50,o.labelScale);
        drag(510,477,612,477);
        assertEquals(200,o.labelScale);
        click(534,477);
        assertEquals(125,o.labelScale);
        assertEquals(70,o.backgroundTransparency);
        assertEquals(100,prefs.scale);
        var file=dir.resolve("momohub.json");
        Files.writeString(file,"{\"players\":{\"labelScale\":500}}");
        var p=Preferences.load(file);
        assertEquals(200,p.players.labelScale);
        p.players.labelScale=75;
        assertTrue(p.save());
        assertEquals(75,Preferences.load(file).players.labelScale);
        p.resetModule("players");
        assertEquals(100,p.players.labelScale);
    }

    @Test void playerBackgroundSliderOnlyChangesTransparency(@TempDir Path dir) throws Exception {
        paint();
        click(520,551);
        var o=prefs.players;
        var before=java.util.Set.copyOf(o.details);
        assertEquals(70,o.backgroundTransparency);
        drag(560,532,612,532);
        assertEquals(100,o.backgroundTransparency);
        drag(560,532,451,532);
        assertEquals(0,o.backgroundTransparency);
        assertEquals(before,o.details);
        assertTrue(o.showInfo);
        var file=dir.resolve("momohub.json");
        Files.writeString(file,"{\"players\":{\"backgroundTransparency\":120}}");
        var p=Preferences.load(file);
        assertEquals(100,p.players.backgroundTransparency);
        p.players.backgroundTransparency=83;
        assertTrue(p.save());
        assertEquals(83,Preferences.load(file).players.backgroundTransparency);
        p.resetModule("players");
        assertEquals(70,p.players.backgroundTransparency);
    }

    @Test void playerDisplayPersistsAndResetsIndependently(@TempDir Path dir) throws Exception {
        Path file=dir.resolve("momohub.json");
        Files.writeString(file,"""
            {"enabled":["store"],"shortcuts":{"store":"G"},"players":{"hidden":["HEAD","unknown"],"details":null}}
            """);
        var p=Preferences.load(file);
        assertFalse(p.active("players"));
        assertEquals(70,p.players.backgroundTransparency);
        assertEquals(100,p.players.labelScale);
        assertEquals(java.util.Set.of(Slot.HEAD),p.players.hidden);
        assertTrue(p.players.details.isEmpty());
        p.toggle("players");
        p.shortcuts.put("players","H");
        p.players.showAll=true;
        p.players.hideId=true;
        p.players.hidden=java.util.EnumSet.allOf(Slot.class);
        assertTrue(p.save());
        var saved=Preferences.load(file);
        assertTrue(saved.active("players"));
        assertEquals("H",saved.shortcuts.get("players"));
        assertTrue(saved.players.hideId && saved.players.showAll);
        assertEquals(6,saved.players.hidden.size());
        assertFalse(saved.players.showDetails(true));
        saved.resetModule("players");
        assertFalse(saved.active("players"));
        assertEquals(java.util.Map.of("store","G"),saved.shortcuts);
        assertTrue(saved.active("store"));
        assertEquals(java.util.Set.of(Detail.HEALTH, Detail.LATENCY, Detail.MODE, Detail.HANDS, Detail.ARMOR),saved.players.details);
        assertTrue(saved.players.hidden.isEmpty());
        assertFalse(saved.players.hideId || saved.players.showAll);
    }

    @Test void ghastFormFollowsConfigDesign(@TempDir Path dir) throws Exception {
        Path file=dir.resolve("momohub.json");
        Files.writeString(file,"{\"enabled\":[\"ghast\"],\"shortcuts\":{\"ghast\":\"G\"}}");
        var p=Preferences.load(file);
        assertFalse(p.ghast.alwaysSprint);
        assertTrue(p.ghast.hideGhast);
        assertFalse(p.active("ghast"));
        assertFalse(p.shortcuts.containsKey("ghast"));
        var view=new Hub(p,new Updates(null,null),()->{});
        view.paint(canvas);
        view.click(177,340,0);
        view.release(177,340,0);
        view.paint(canvas);
        assertTrue(view.click(707,185,0));
        assertTrue(p.active("ghast"));
        for(int[] xy:new int[][]{{104,245},{674,312},{211,245},{674,312}}) {
            assertTrue(view.click(xy[0],xy[1],0));
            view.release(xy[0],xy[1],0);
            view.paint(canvas);
        }
        assertTrue(p.ghast.alwaysSprint);
        assertFalse(p.ghast.hideGhast);
        for(int[] xy:new int[][]{{104,245},{674,312},{211,245},{674,312}}) {
            assertTrue(view.click(xy[0],xy[1],0));
            view.release(xy[0],xy[1],0);
            view.paint(canvas);
        }
        assertFalse(p.ghast.alwaysSprint);
        assertTrue(p.ghast.hideGhast);
        assertTrue(view.click(318,245,0));
        view.release(318,245,0);
        view.paint(canvas);
        assertTrue(view.click(575,312,0));
        view.release(575,312,0);
        view.capture("H");
        assertEquals("H",p.shortcuts.get("ghast"));
    }

    @Test void tradeFormFollowsConfigDesign(@TempDir Path dir) throws Exception {
        Path file=dir.resolve("momohub.json");
        Files.writeString(file,"{\"enabled\":[\"trade\"],\"shortcuts\":{\"trade\":\"T\"}}");
        var p=Preferences.load(file);
        assertFalse(p.active("trade"));
        assertFalse(p.shortcuts.containsKey("trade"));
        assertEquals("all",p.trade.villagerProfession);
        assertEquals(5.0,p.trade.tradeRange);
        assertEquals(200,p.trade.tradeCooldownTicks);
        assertEquals(20,p.trade.villagerCooldownTicks);
        var view=new Hub(p,new Updates(null,null),()->{});
        view.paint(canvas);
        assertTrue(view.click(583,312,0));
        view.release(583,312,0);
        view.paint(canvas);
        assertTrue(view.click(707,185,0));
        assertTrue(p.active("trade"));
        // 目标：勾选农民和图书管理员，交易距离改为 6 格，目标冷却改为 0.5 秒。
        assertTrue(view.click(612,312,0));
        view.release(612,312,0);
        view.paint(canvas);
        for(int[] xy:new int[][]{{404,260},{404,346}}) {
            assertTrue(view.click(xy[0],xy[1],0));
            view.release(xy[0],xy[1],0);
            view.paint(canvas);
        }
        view.escape(); view.paint(canvas);
        assertEquals("minecraft:farmer,minecraft:librarian",p.trade.villagerProfession);
        assertTrue(view.click(674,367,0));
        view.release(674,367,0);
        view.paint(canvas);
        view.type("6");
        view.enter();
        view.paint(canvas);
        assertEquals(6.0,p.trade.tradeRange);
        assertTrue(view.click(674,477,0));
        view.release(674,477,0);
        view.paint(canvas);
        view.type("0.5");
        view.enter();
        view.paint(canvas);
        assertEquals(10,p.trade.villagerCooldownTicks);
        assertTrue(view.click(674,532,0));
        view.release(674,532,0);
        view.paint(canvas);
        assertTrue(p.trade.sneak);
        // 丢弃：模式切换并添加物品列表。
        assertTrue(view.click(211,245,0));
        view.release(211,245,0);
        view.paint(canvas);
        assertTrue(view.click(600,312,0));
        view.release(600,312,0);
        view.paint(canvas);
        assertTrue(view.click(550,303,0));
        view.release(550,303,0);
        view.paint(canvas);
        assertEquals(TradeOptions.DropMode.AFTER_TRADE,p.trade.dropMode);
        assertTrue(view.click(600,367,0));
        view.release(600,367,0);
        view.paint(canvas);
        assertTrue(view.click(400,438,0));
        view.release(400,438,0);
        view.paint(canvas);
        view.type("minecraft:emerald");
        view.enter();
        view.paint(canvas);
        assertEquals("minecraft:emerald",p.trade.dropItems);
        view.escape(); view.paint(canvas);
        // 进阶：切换捕鱼、关闭界面和调试。
        assertTrue(view.click(318,245,0));
        view.release(318,245,0);
        view.paint(canvas);
        assertTrue(view.click(674,367,0));
        view.release(674,367,0);
        view.paint(canvas);
        assertTrue(view.click(674,422,0));
        view.release(674,422,0);
        view.paint(canvas);
        assertTrue(view.click(674,532,0));
        view.release(674,532,0);
        view.paint(canvas);
        assertTrue(p.trade.fishingMode);
        assertFalse(p.trade.autoCloseMerchantScreen);
        assertTrue(p.trade.debug);
        // 按键：录入快捷键。
        assertTrue(view.click(425,245,0));
        view.release(425,245,0);
        view.paint(canvas);
        assertTrue(view.click(575,312,0));
        view.release(575,312,0);
        view.capture("T");
        assertEquals("T",p.shortcuts.get("trade"));
    }

    @Test void vaultFormFollowsConfigDesignAndValidatesItemId(@TempDir Path dir) throws Exception {
        Path file=dir.resolve("momohub.json");
        Files.writeString(file,"{\"enabled\":[\"vault\"],\"shortcuts\":{\"vault\":\"V\"}}");
        var p=Preferences.load(file);
        assertFalse(p.active("vault"));
        assertFalse(p.shortcuts.containsKey("vault"));
        assertEquals(VaultOptions.VaultKind.ALL,p.vault.kind);
        assertEquals(VaultColors.RED,p.vault.ominousColor);
        assertEquals(VaultColors.YELLOW,p.vault.normalColor);
        assertEquals(512,p.vault.rangeBlocks);
        int[] requests={0,0};
        p.calculateVaultPath=()->requests[0]++;
        p.clearVaultPath=()->requests[1]++;
        int[] resets={0};
        p.resetNearbyVaults=()->resets[0]++;
        var view=new Hub(p,new Updates(null,null),()->{});
        view.paint(canvas);
        // 第 5 个功能在第一列第三行；点击名称打开配置页。
        assertTrue(view.click(229,405,0));
        view.release(229,405,0);
        view.paint(canvas);
        assertTrue(view.click(707,185,0));
        assertTrue(p.active("vault"));
        // 显示：切换为仅普通宝库，不祥宝库颜色改为橙色，范围改为 96 格。
        assertTrue(view.click(600,312,0));
        view.release(600,312,0);
        view.paint(canvas);
        assertTrue(view.click(404,346,0));
        view.release(404,346,0);
        view.paint(canvas);
        assertEquals(VaultOptions.VaultKind.NORMAL,p.vault.kind);
        assertTrue(view.click(674,367,0));
        view.release(674,367,0);
        view.paint(canvas);
        assertTrue(view.click(550,303,0));
        view.release(550,303,0);
        view.paint(canvas);
        assertEquals(VaultColors.ORANGE,p.vault.ominousColor);
        assertTrue(view.click(674,477,0));
        view.release(674,477,0);
        view.paint(canvas);
        view.type("96");
        view.enter();
        view.paint(canvas);
        assertEquals(96,p.vault.rangeBlocks);
        assertTrue(view.click(585,245,0));
        view.release(585,245,0);
        view.paint(canvas);
        assertEquals(512,p.vault.pathRangeBlocks);
        assertTrue(view.click(674,312,0));
        view.release(674,312,0);
        view.paint(canvas);
        view.type("900");
        view.enter();
        view.paint(canvas);
        assertEquals(640,p.vault.pathRangeBlocks);
        assertEquals(640,Preferences.load(file).vault.pathRangeBlocks);
        assertTrue(view.click(560,367,0));
        view.release(560,367,0);
        view.paint(canvas);
        assertArrayEquals(new int[]{1,0},requests);
        assertTrue(view.click(674,367,0));
        view.release(674,367,0);
        view.paint(canvas);
        assertArrayEquals(new int[]{1,1},requests);
        // 追踪线：关闭开关，开启物品限制，编辑物品 ID 并校验非法输入。
        assertTrue(view.click(211,245,0));
        view.release(211,245,0);
        view.paint(canvas);
        assertTrue(view.click(674,312,0));
        view.release(674,312,0);
        view.paint(canvas);
        assertFalse(p.vault.renderTracers);
        assertTrue(view.click(674,422,0));
        view.release(674,422,0);
        view.paint(canvas);
        assertTrue(p.vault.tracerRequiresItem);
        assertTrue(view.click(674,477,0));
        view.release(674,477,0);
        view.paint(canvas);
        view.type("bad id!");
        view.enter();
        view.paint(canvas);
        assertEquals(VaultOptions.DEFAULT_KEYS,p.vault.tracerItems);
        view.selectAll();
        view.type("torch");
        view.enter();
        view.paint(canvas);
        assertEquals("minecraft:torch",p.vault.tracerItems.getLast());
        view.escape(); view.paint(canvas);
        // 已开启：模式切换为使用其他颜色，颜色改为青色。
        assertTrue(view.click(294,245,0));
        view.release(294,245,0);
        view.paint(canvas);
        assertTrue(view.click(600,312,0));
        view.release(600,312,0);
        view.paint(canvas);
        assertTrue(view.click(550,303,0));
        view.release(550,303,0);
        view.paint(canvas);
        assertEquals(VaultOptions.ExcludedMode.OTHER_COLOR,p.vault.excludedMode);
        assertTrue(view.click(674,367,0));
        view.release(674,367,0);
        view.paint(canvas);
        assertTrue(view.scroll(555,375,3)); view.paint(canvas);
        assertTrue(view.click(550,432,0));
        view.release(550,432,0);
        view.paint(canvas);
        assertEquals(VaultColors.CYAN,p.vault.excludedColor);
        assertEquals(64,p.vault.resetRadius);
        assertTrue(view.click(550,422,0));
        view.release(550,422,0);
        view.type("10000");
        assertEquals(0,resets[0]);
        assertTrue(view.click(674,422,0));
        view.release(674,422,0);
        view.paint(canvas);
        assertEquals(9999,Preferences.load(file).vault.resetRadius);
        assertEquals(1,resets[0]);
        // 刷新：启用定时刷新，刷新范围改为所有维度，冷却 120 秒，重置时刻 6 时。
        assertTrue(view.click(391,245,0));
        view.release(391,245,0);
        view.paint(canvas);
        assertTrue(view.click(674,312,0));
        view.release(674,312,0);
        view.paint(canvas);
        assertTrue(p.vault.refreshEnabled);
        assertTrue(view.click(600,367,0));
        view.release(600,367,0);
        view.paint(canvas);
        assertTrue(view.click(404,303,0));
        view.release(404,303,0);
        view.paint(canvas);
        assertEquals(VaultOptions.RefreshScope.SERVER_ALL_DIMENSIONS,p.vault.refreshScope);
        assertTrue(view.click(674,477,0));
        view.release(674,477,0);
        view.paint(canvas);
        view.type("120");
        view.enter();
        view.paint(canvas);
        assertEquals(120,p.vault.refreshCooldownSeconds);
        assertTrue(view.click(674,532,0));
        view.release(674,532,0);
        view.paint(canvas);
        view.type("6");
        view.enter();
        view.paint(canvas);
        assertEquals(6,p.vault.dailyResetHour);
        // 按键：录入快捷键。
        assertTrue(view.click(682,245,0));
        view.release(682,245,0);
        view.paint(canvas);
        assertTrue(view.click(575,312,0));
        view.release(575,312,0);
        view.capture("V");
        assertEquals("V",p.shortcuts.get("vault"));
    }

    @Test void tradeHooksAreSelectedPerVersionAndClientSide() {
        assertEquals(java.util.List.of("MerchantOffersMixin"),TradeMixinPlugin.select("26.1.2",true));
        assertEquals(java.util.List.of("v262.MerchantOffersMixin"),TradeMixinPlugin.select("26.2",true));
        assertEquals(java.util.List.of("v263.MerchantOffersMixin"),TradeMixinPlugin.select("26.3",true));
        assertEquals(java.util.List.of("legacy.MerchantOffersMixin"),TradeMixinPlugin.select("1.21.11",true));
        assertTrue(TradeMixinPlugin.select("26.1.2",false).isEmpty());
    }

    @Test void ghastHooksAreSelectedPerVersionAndClientSide() {
        String[] client = {"GhastMixin","LocalInputMixin","JumpMixin","ScreenMixin","PassengerSyncMixin",
            "SeatAccess","GhastStateMixin","GhastRendererMixin","DispatcherMixin"};
        var expected = new java.util.ArrayList<String>();
        expected.add("VehicleMixin");
        for (String name : client) expected.add(name);
        assertEquals(expected, GhastMixinPlugin.select("26.1.2", true));
        assertEquals(java.util.List.of("VehicleMixin"), GhastMixinPlugin.select("26.1.2", false));
        assertEquals(java.util.List.of("v262.VehicleMixin"), GhastMixinPlugin.select("26.2", false));
        assertTrue(GhastMixinPlugin.select("26.3", true).contains("v263.DispatcherMixin"));
        assertTrue(GhastMixinPlugin.select("1.21.11", true).contains("legacy.LocalInputMixin"));
    }

    @Test void optionalShulkerHooksAreVersioned() {
        assertTrue(ShulkerMixinPlugin.select("26.2",id->false).isEmpty());
        assertEquals(java.util.List.of("v263.ItemScrollerMixin","v263.ItemTypeMixin","v263.TweakerooMixin"),
            ShulkerMixinPlugin.select("26.3",id->true));
        assertEquals(java.util.List.of("legacy.ItemScrollerMixin"),
            ShulkerMixinPlugin.select("1.21.11","itemscroller"::equals));
        assertEquals(java.util.List.of("v262.ItemTypeMixin"),
            ShulkerMixinPlugin.select("26.2","ipn"::equals));
        assertEquals(java.util.List.of("v263.TweakerooMixin"),
            ShulkerMixinPlugin.select("26.3","tweakeroo"::equals));
        assertEquals(java.util.List.of("ItemScrollerMixin","ItemTypeMixin","TweakerooMixin"),
            ShulkerMixinPlugin.select("26.1.2",java.util.Set.of("itemscroller","inventoryprofilesnext","tweakeroo")::contains));
    }

    @Test void hoverRestoresOriginalPixels() {
        paint();
        int[] expected=canvas.getRGB(0,0,560,371,null,0,560);
        for(int[] point:new int[][]{{110,241},{271,269},{648,484},{570,113},{-1,-1}}) {
            hub.move(point[0],point[1]);
            assertTrue(hub.needsPaint());
            paint();
        }
        assertArrayEquals(expected,canvas.getRGB(0,0,560,371,null,0,560));
    }

    @Test void searchFavoritesAndActiveFilters() {
        paint();
        hub.search();
        hub.type("zdhf");
        paint();
        hub.enter();
        paint();
        hub.escape(); paint();
        click(312,269);
        assertTrue(prefs.favorites.contains("reply"));
        hub.escape(); paint();
        click(375,187);
        click(360,269);
        assertTrue(prefs.enabled.contains("reply"));
        click(312,269);
        paint();
        assertTrue(prefs.favorites.isEmpty());
        click(453,187);
        click(360,269);
        assertTrue(prefs.enabled.isEmpty());
        click(405,423);
        click(302,187);
        click(666,269);
        assertEquals(java.util.Set.of("soul"),prefs.favorites);
        assertTrue(Feature.ALL.get(6).matches("按钮命令"));
    }

    @Test void settingsAndKeyboardNavigation() {
        paint();
        hub.tab(1); hub.tab(1); hub.enter(); paint();
        click(221,190); click(598,503);
        click(623,307);
        assertEquals(2,prefs.mirror);
        click(435,114);
        click(312,269);
        assertTrue(prefs.favorites.contains("shulker"));
    }

    @Test void preferencesRoundTripAndRecover(@TempDir Path dir) throws Exception {
        Path config=dir.resolve("config/momohub.json");
        Preferences p=Preferences.load(config);
        assertFalse(p.automatic);
        p.automatic=true;
        p.scale=85; p.size=0;
        p.shortcuts.put("hub","Ctrl+G");
        p.toggle("trade");
        p.mirror=1;
        p.favorites.add("vault");
        assertTrue(p.save());
        Preferences loaded=Preferences.load(config);
        assertTrue(loaded.automatic);
        assertEquals(85,loaded.scale);
        assertEquals(0,loaded.size);
        assertEquals(p.shortcuts,loaded.shortcuts);
        assertEquals(p.enabled,loaded.enabled);
        assertEquals(1,loaded.mirror);
        assertEquals(p.favorites,loaded.favorites);
        Files.writeString(config,"{bad");
        Preferences recovered=Preferences.load(config);
        assertFalse(recovered.automatic);
        assertTrue(recovered.save());
        try(var files=Files.list(config.getParent())) { assertEquals(2,files.count()); }
    }

    @Test void platformSelectionAndModifiers() {
        assertEquals("dev.momohub.legacy.",VersionAdapter.prefix("1.21.11"));
        for(String version:new String[]{"26.1","26.1.1","26.1.2"}) assertEquals("dev.momohub.",VersionAdapter.prefix(version));
        assertEquals("dev.momohub.v262.",VersionAdapter.prefix("26.2"));
        assertEquals("dev.momohub.v263.",VersionAdapter.prefix("26.3"));
        for (String game : java.util.List.of("26.4", "26.4.1")) {
            assertEquals("dev.momohub.v264.", VersionAdapter.prefix(game));
            assertTrue(GhastMixinPlugin.select(game,true).contains("v264.DispatcherMixin"));
            assertEquals(java.util.List.of("v264.MerchantOffersMixin"),TradeMixinPlugin.select(game,true));
            assertEquals(java.util.List.of("v264.TweakerooMixin"),ShulkerMixinPlugin.select(game,"tweakeroo"::equals));
        }
        assertEquals("Ctrl+Alt+Shift+G",Keys.combo(new KeyEvent(71,0,7)));
        assertEquals("左Shift",Keys.combo(new KeyEvent(340,0,1)));
    }

    @Test void aisleAxisPersistsAndResets(@TempDir Path dir) throws Exception {
        var file=dir.resolve("prefs.json");
        var data=Preferences.load(file);
        assertEquals(0,data.store.aisleAxis);
        var view=new Hub(data,new Updates(null,null),()->{});
        view.paint(canvas);
        for(int[] point:new int[][]{{133,551},{660,532},{484,346}}) {
            assertTrue(view.click(point[0],point[1],0));
            view.release(point[0],point[1],0);
            view.paint(canvas);
        }
        assertEquals(2,data.store.aisleAxis);
        var saved=Preferences.load(file);
        assertEquals(2,saved.store.aisleAxis);
        saved.resetModule("store");
        assertEquals(0,saved.store.aisleAxis);
        Files.writeString(file,"{\"store\":{\"aisleAxis\":7}}");
        assertEquals(0,Preferences.load(file).store.aisleAxis);
    }

    @Test void storeConfigAndAction(@TempDir Path dir) {
        var data=Preferences.load(dir.resolve("prefs.json"));
        int[] runs={0};
        data.syncStore=()->{assertEquals(45,data.store.radius); runs[0]++;};
        var view=new Hub(data,new Updates(null,null),()->{});
        assertFalse(data.active("store"));
        assertTrue(data.store.servux);
        assertFalse(data.store.cushion);
        assertEquals(32,data.store.radius);
        view.paint(canvas);
        for(int[] point:new int[][]{{133,551},{707,312},{707,422},{347,477}}) {
            assertTrue(view.click(point[0],point[1],0));
            view.release(point[0],point[1],0);
            view.paint(canvas);
        }
        assertEquals(1,data.store.radius);
        assertTrue(view.scroll(357,477,1));
        assertEquals(2,data.store.radius);
        assertFalse(view.scroll(666,477,1));
        view.paint(canvas);
        assertTrue(view.click(552,477,0));
        view.release(552,477,0);
        view.type("45");
        view.paint(canvas);
        assertTrue(view.click(666,477,0));
        view.release(666,477,0);
        assertEquals(1,runs[0]);
        var saved=Preferences.load(dir.resolve("prefs.json"));
        assertEquals(45,saved.store.radius);
        assertFalse(saved.store.servux);
        assertTrue(saved.store.cushion);
        saved.resetModule("store");
        assertTrue(saved.store.servux);
        assertFalse(saved.store.cushion);
    }

    @Test void clientCommandRequestsMenuOnce() throws Exception {
        var dispatcher=new com.mojang.brigadier.CommandDispatcher<Object>();
        int[] count={0};
        MomoHub.register(dispatcher,()->count[0]++);
        assertEquals(1,dispatcher.execute("momohub",new Object()));
        assertEquals(1,count[0]);
        assertTrue(dispatcher.parse("momohub store sync 128",new Object()).getExceptions().isEmpty());
        assertThrows(com.mojang.brigadier.exceptions.CommandSyntaxException.class,
            ()->dispatcher.execute("momohub store sync 129",new Object()));
    }
}
