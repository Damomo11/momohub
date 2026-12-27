package dev.momohub.account;

import dev.momohub.Preferences;
import dev.momohub.ui.AccountPanel;
import dev.momohub.ui.Hub;
import dev.momohub.update.Updates;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class AccountPanelTest implements AccountPanel.Actions {
    @TempDir Path folder;
    private final Preferences prefs=new Preferences();
    private final Hub hub=new Hub(prefs,new Updates(null,null),this::close);
    private final BufferedImage frame=new BufferedImage(Hub.CANVAS_W,Hub.CANVAS_H,BufferedImage.TYPE_INT_ARGB);
    private UUID login;
    private boolean interactive, remember, cancelled, closed;

    private static UUID id(String name) {
        return UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
    private AccountStore many() {
        var store=new AccountStore(folder);
        String[] names={"Momo_01","Aether","Akari_02","AlpineFox","AmberLeaf","Aoi","ArcticMoon",
            "AzurePine","BlueBerry","Breeze_7","Cedar","CloudCraft","CocoaBean","Comet","Coral_3",
            "CrystalLake","DawnMist","Dewdrop","Ember","Frost","JadeRabbit","LakeSide",
            "Luna","Maple","Mint","MistyRain","NorthStar","Ocean","River","SnowBlock","WinterSky","Yuki"};
        for(String name:names) store.save(id(name),name,"fixture",!name.equals("Cedar"));
        new AccountPanel(hub,prefs,store,this,id("Momo_01"),"Momo_01",null);
        hub.paint(frame);
        return store;
    }
    private void preview(String name) throws Exception {
        Path path=Path.of("build/previews").resolve(name+".png");
        Files.createDirectories(path.getParent());
        ImageIO.write(frame,"png",path.toFile());
    }
    private void click(int x,int y) {
        assertTrue(hub.click(x,y,0));
        hub.release(x,y,0);
        hub.paint(frame);
    }
    @Override public void login(UUID id,boolean interactive,boolean remember) {
        login=id; this.interactive=interactive; this.remember=remember;
    }
    @Override public void useOffline(AccountStore.Profile profile) { login=profile.id(); }
    @Override public void close() { closed=true; }
    @Override public void cancel() { cancelled=true; }
    @Override public void openBrowser() { fail(); }
    @Override public void copy(String code) { fail(); }

    @Test void manyAccountsSearchAndScroll() throws Exception {
        many();
        preview("accounts-many");
        click(70,240);
        assertEquals(id("Momo_01"),login);
        hub.escape();
        assertTrue(cancelled);
        hub.paint(frame);
        hub.scroll(160,310,-200);
        hub.paint(frame);
        click(315,488);
        assertEquals(id("Yuki"),login);
        hub.escape();
        hub.paint(frame);
        hub.search();
        hub.type("aRcTiC");
        hub.paint(frame);
        hub.enter();
        assertEquals(id("ArcticMoon"),login);
        assertFalse(interactive);
    }

    @Test void scrollbarAndManagement() {
        var store=many();
        click(755,512);
        click(490,488);
        click(345,443);
        assertNotNull(store.find(id("Yuki")));
        click(651,443);
        assertNull(store.find(id("Yuki")));
        assertEquals(31,store.list().size());
        assertNull(login);
    }

    @Test void cardHoverRepaintsBothTheCardAndMenuArea() {
        many();
        hub.move(490,240);
        hub.paint(frame);
        hub.move(309,240);
        hub.paint(frame);
        var fresh=new BufferedImage(Hub.CANVAS_W,Hub.CANVAS_H,BufferedImage.TYPE_INT_ARGB);
        hub.paint(fresh);
        int x=285+Hub.PAD, y=220+Hub.PAD, width=224, height=44;
        assertArrayEquals(fresh.getRGB(x,y,width,height,null,0,width),
            frame.getRGB(x,y,width,height,null,0,width));
    }

    @Test void addTemporaryAndCancel() throws Exception {
        var store=new AccountStore(folder);
        new AccountPanel(hub,prefs,store,this,id("TestPlayer"),"TestPlayer",null);
        hub.paint(frame);
        preview("accounts-empty");
        click(634,113);
        click(670,314);
        preview("accounts-add");
        if(store.supportsSaving()) click(715,333);
        click(601,444);
        assertTrue(interactive);
        assertFalse(remember);
        hub.escape();
        assertTrue(cancelled);
        assertFalse(closed);
        hub.escape();
        assertTrue(closed);
    }

    @Test void dragSwapsAccountsAndLoginKeepsTheCurrentOrder() {
        var store=new AccountStore(folder);
        var first=store.addOffline("First");
        var second=store.addOffline("Second");
        var panel=new AccountPanel(hub,prefs,store,this,first.id(),first.name(),null);
        hub.paint(frame);
        assertTrue(hub.click(70,240,0));
        assertTrue(hub.drag(320,240,0));
        assertTrue(hub.release(320,240,0));
        assertNull(login);
        assertEquals(second.id(),new AccountStore(folder).list().getFirst().id());
        panel.completed(first.id(),first.name(),null);
        hub.paint(frame);
        click(70,240);
        assertEquals(second.id(),login);
    }

    @Test void offlineAddValidatesNameAndUsesOfflineSwitch() throws Exception {
        var store=new AccountStore(folder);
        new AccountPanel(hub,prefs,store,this,id("TestPlayer"),"TestPlayer",null);
        hub.paint(frame);
        click(634,113);
        click(669,389);
        preview("accounts-offline");
        hub.type("invalid name");
        hub.enter();
        assertNull(login);
        assertTrue(hub.selectAll());
        hub.type("Local_01");
        hub.enter();
        var profile=new AccountStore(folder).find(AccountStore.offlineId("Local_01"));
        assertTrue(profile.offline());
        assertEquals(profile.id(),login);
        assertThrows(java.io.IOException.class,()->store.grant(profile.id()));
    }
}
