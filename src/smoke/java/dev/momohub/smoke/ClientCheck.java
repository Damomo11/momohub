package dev.momohub.smoke;

import dev.momohub.MomoHub;
import dev.momohub.reply.runtime.ButtonCommandExtractor;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import dev.momohub.ui.Hub;
import dev.momohub.ui.HubScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Screenshot;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.input.KeyEvent;
import java.io.File;
import static com.mojang.blaze3d.platform.InputConstants.*;

public final class ClientCheck implements ClientModInitializer {
    private int ticks;
    private volatile int saved;
    private static final boolean CARPET=Boolean.getBoolean("momohub.carpetSmoke");
    @Override public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if(client.getOverlay()!=null) return;
            if(++ticks==12) client.setScreen(MomoHub.screen(client.screen));
            if(CARPET) {
                if(ticks==20) {
                    var loader=FabricLoader.getInstance();
                    boolean camera=loader.isModLoaded("momohub_camera");
                    if(camera && loader.isModLoaded("souloutplus")) {
                        var bridge=loader.getEntrypoints("momohub:soul",dev.momohub.soul.SoulEngine.class).getFirst();
                        if(!bridge.getClass().getName().equals("dev.momohub.camera.config.Configs"))
                            throw new AssertionError("Wrong camera bridge");
                        System.out.println("MomoHub standalone coexistence verified");
                    }
                    var first=Component.literal("Run").withStyle(s->s.withClickEvent(new ClickEvent.RunCommand("/team join Momo")));
                    var second=Component.literal("Suggest").withStyle(s->s.withClickEvent(new ClickEvent.SuggestCommand("/team leave")));
                    var commands=ButtonCommandExtractor.extract(Component.empty().append(first).append(second).append(first));
                    if(!commands.equals(java.util.List.of("/team join Momo","/team leave"))) throw new AssertionError("Button commands");
                    System.out.println("MomoHub reply buttons verified");
                    if(camera!=loader.isModLoaded("malilib")) throw new AssertionError("Embedded camera resolution");
                    if(camera && loader.getEntrypoints("momohub:soul",dev.momohub.soul.SoulEngine.class).size()!=1)
                        throw new AssertionError("MomoHub camera bridge");
                    System.out.println("MomoHub embedded camera initialized="+camera);
                    boolean expected=loader.isModLoaded("litematica") && loader.isModLoaded("malilib");
                    var actual=loader.getModContainer("autocarpet");
                    if(expected!=actual.isPresent()) throw new AssertionError("Embedded AutoCarpet resolution");
                    if(expected!=loader.isModLoaded("dev_babbaj_nether-pathfinder"))
                        throw new AssertionError("Shared pathfinder resolution");
                    if(expected) {
                        exerciseWorldCaches();
                        try {
                            Class.forName("dev.babbaj.pathfinder.NetherPathfinder",false,ClientCheck.class.getClassLoader());
                        } catch(ClassNotFoundException e) {
                            throw new AssertionError("Shared pathfinder class is missing",e);
                        }
                    }
                    if(expected && !java.nio.file.Files.isRegularFile(loader.getGameDir()
                        .resolve("schematics/momomap/platform/momo制图平台.litematic")))
                        throw new AssertionError("AutoCarpet failed to initialize its platform template");
                    System.out.println("MomoHub embedded AutoCarpet initialized="+expected);
                }
                if(ticks==36 && FabricLoader.getInstance().isModLoaded("autocarpet")) checkCacheWorkers();
                if(client.screen instanceof HubScreen screen) {
                    if(ticks==25) click(screen,510,269);
                    if(ticks==36) click(screen,311,246);
                    if(ticks==54) click(screen,73,185);
                    if(ticks==58) click(screen,546,478);
                    if(ticks==65) click(screen,640,246);
                    if(ticks==81) click(screen,73,185);
                    if(ticks==85) click(screen,270,269);
                    if(ticks==89) {
                        screen.keyPressed(new KeyEvent(KEY_RCONTROL,0,0));
                        screen.keyReleased(new KeyEvent(KEY_RCONTROL,0,0));
                        checkBinding("shulker","右Ctrl");
                    }
                    if(ticks==93) click(screen,624,269);
                    if(ticks==97) {
                        screen.keyPressed(new KeyEvent(KEY_Z,0,0));
                        screen.keyPressed(new KeyEvent(KEY_X,0,0));
                        screen.keyReleased(new KeyEvent(KEY_X,0,0));
                        screen.keyReleased(new KeyEvent(KEY_Z,0,0));
                        checkBinding("carpet","Z+X");
                        System.out.println("MomoHub chord capture verified");
                    }
                    if(ticks==108) click(screen,540,354);
                    if(ticks==112) click(screen,621,312);
                    if(ticks==117) {
                        click(screen,395,262);
                        screen.mouseScrolled(0,0,0,-4);
                    }
                    if(ticks==129) click(screen,753,193);
                    if(ticks==133) click(screen,666,367);
                    if(ticks==138) screen.keyPressed(new KeyEvent(KEY_END,0,0));
                    if(ticks==150) click(screen,560,112);
                    if(ticks==46 || ticks==75 || ticks==103 || ticks==124 || ticks==141 || ticks==159) {
                        String name=ticks==46?"carpet.png":ticks==75?"soul.png":ticks==103?"chord.png":ticks==124?"multi.png":ticks==141?"inline.png":"plugins.png";
                        Screenshot.grab(new File("."),name,client.getMainRenderTarget(),1,msg->saved++);
                    }
                }
                if(saved>=6 || ticks>210) client.stop();
                return;
            }
            if(client.screen instanceof HubScreen screen) {
                if(ticks==55 || ticks==83 || ticks==92 || ticks==118 || ticks==151) {
                    String name=ticks==55?"drag.png":ticks==83?"overview.png":ticks==92?"motion.png":ticks==118?"settings.png":"updates.png";
                    Screenshot.grab(new File("."),name,client.getMainRenderTarget(),1,msg->saved++);
                }
                if(ticks==25) click(screen,357,269);
                if(ticks==33) click(screen,270,269);
                if(ticks==39) { screen.keyPressed(new KeyEvent(71,0,2)); screen.keyReleased(new KeyEvent(71,0,2)); }
                if(ticks==44) screen.mouseClicked(mouse(screen,73,269),false);
                if(ticks==47) screen.mouseDragged(mouse(screen,454,325),1,1);
                if(ticks==66) screen.mouseReleased(mouse(screen,455,355));
                if(ticks==99) click(screen,667,113);
                if(ticks==135) click(screen,220,191);
            }
            if(saved==5 || ticks>230) client.stop();
        });
    }
    // Create the same long-lived jobs as visiting two dimensions without loading a player save.
    private static void exerciseWorldCaches() {
        try {
            var type=Class.forName("baritone.cache.WorldData");
            var constructor=type.getDeclaredConstructor(java.nio.file.Path.class,
                net.minecraft.world.level.dimension.DimensionType.class,net.minecraft.resources.ResourceKey.class);
            constructor.setAccessible(true);
            for(int i=0;i<2;i++) {
                var world=constructor.newInstance(java.nio.file.Path.of("cache-check",Integer.toString(i)),
                    null,net.minecraft.world.level.Level.OVERWORLD);
                type.getMethod("onClose").invoke(world);
            }
        } catch(ReflectiveOperationException ex) {
            throw new AssertionError("Cannot exercise embedded Baritone cache",ex);
        }
    }
    private static void checkCacheWorkers() {
        int workers=0;
        for(var entry:Thread.getAllStackTraces().entrySet()) {
            for(var frame:entry.getValue()) {
                if(!frame.getClassName().startsWith("baritone.cache.CachedWorld")) continue;
                if(!entry.getKey().isDaemon()) throw new AssertionError("Baritone blocks JVM exit: "+entry.getKey());
                workers++;
                break;
            }
        }
        if(workers<4) throw new AssertionError("Missing Baritone cache jobs: "+workers);
        System.out.println("MomoHub verified daemon cache workers="+workers);
    }
    private void checkBinding(String id,String expected) {
        var file=FabricLoader.getInstance().getConfigDir().resolve("momohub.json");
        var actual=dev.momohub.Preferences.load(file).shortcuts.get(id);
        if(!expected.equals(actual)) throw new AssertionError("Binding "+id+" expected "+expected+" got "+actual);
    }
    private void click(HubScreen screen,int x,int y) {
        screen.mouseClicked(mouse(screen,x,y),false);
        screen.mouseReleased(mouse(screen,x,y));
    }
    private MouseButtonEvent mouse(HubScreen screen,int x,int y) {
        double scale=0.965*Math.min((double)screen.width/Hub.CANVAS_W,(double)screen.height/Hub.CANVAS_H);
        return new MouseButtonEvent(screen.width/2.0+(x-Hub.WIDTH/2.0)*scale,
            screen.height/2.0+(y-Hub.HEIGHT/2.0)*scale,new MouseButtonInfo(MOUSE_BUTTON_LEFT,0));
    }
}
