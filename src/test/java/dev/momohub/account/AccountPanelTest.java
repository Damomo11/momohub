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

    @Test void addTemporaryAndCancel() throws Exception {
        var store=new AccountStore(folder);
        new AccountPanel(hub,prefs,store,this,id("TestPlayer"),"TestPlayer",null);
        hub.paint(frame);
        preview("accounts-empty");
        click(634,113);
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
}
