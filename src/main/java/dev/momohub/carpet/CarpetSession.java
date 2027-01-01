package dev.momohub.carpet;

import static dev.momohub.Texts.t;

import static dev.momohub.Automation.Task.CARPET;

import dev.momohub.Preferences;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.SemanticVersion;
import org.slf4j.LoggerFactory;

public final class CarpetSession {
    public interface Engine {
        void installPlatform();
        void checkWorld();
        boolean running();
        void start(CarpetOptions options);
        void stop();
        void tick(boolean screenOpen);
    }

    private final Preferences prefs;
    private Engine engine;
    private boolean wasRunning;

    public CarpetSession(Preferences prefs,FabricLoader loader) {
        this.prefs=prefs;
        String game=loader.getModContainer("minecraft").orElseThrow().getMetadata().getVersion().getFriendlyString();
        if(game.equals("1.21.11")) prefs.carpetUnavailable=t("ui.map_printing_requires_minecraft_26_1_26_3","自动地毯画需要 Minecraft 26.1–26.4.1");
        else if(!loader.isModLoaded("litematica") || !loader.isModLoaded("malilib"))
            prefs.carpetUnavailable=t("ui.install_litematica_and_malilib","需要安装 Litematica 和 MaLiLib");
        else {
            var version=loader.getModContainer("fabricloader").orElseThrow().getMetadata().getVersion();
            if(version instanceof SemanticVersion semantic && semantic.getVersionComponent(0)==0
                && (semantic.getVersionComponent(1)<19 ||
                    (semantic.getVersionComponent(1)==19 && semantic.getVersionComponent(2)<5)))
                prefs.carpetUnavailable=t("ui.requires_fabric_loader_0_19_5_or_newer","需要 Fabric Loader 0.19.5 或更高");
        }
    }

    public void tick(boolean inWorld,boolean screenOpen) {
        if(prefs.carpetUnavailable!=null) return;
        try {
            if(engine==null) {
                engine=(Engine)Class.forName("com.autocarpet.HubAdapter").getConstructor().newInstance();
                engine.installPlatform();
            }
            engine.checkWorld();
            if(!inWorld || (wasRunning && !engine.running())
                || (engine.running() && !prefs.automation.owns(CARPET))) prefs.carpetActive=false;
            if(!prefs.carpetActive && engine.running()) engine.stop();
            if(prefs.carpetActive && !engine.running() && !screenOpen && inWorld && prefs.automation.acquire(CARPET)) {
                engine.start(prefs.carpet);
                prefs.carpetActive=engine.running();
            }
            if(prefs.carpetActive && engine.running() && inWorld) {
                engine.tick(screenOpen);
                prefs.carpetActive=engine.running();
            }
            wasRunning=engine.running();
            if(!wasRunning) prefs.automation.release(CARPET);
        } catch(ReflectiveOperationException | RuntimeException | LinkageError ex) {
            prefs.automation.release(CARPET);
            prefs.carpetActive=false;
            prefs.carpetUnavailable=t("ui.map_printing_failed_to_start_see_the_game_log","自动地毯画启动失败，请查看游戏日志");
            if(engine!=null) {
                try { if(engine.running()) engine.stop(); }
                catch(RuntimeException | LinkageError cleanup) { ex.addSuppressed(cleanup); }
            }
            LoggerFactory.getLogger("MomoHub").error("AutoCarpet integration failed",ex);
        }
    }
}
