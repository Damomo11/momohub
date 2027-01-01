package dev.momohub;

import static dev.momohub.Texts.t;

import dev.momohub.platform.ScreenCompat;
import dev.momohub.ghast.runtime.FlightClient;
import dev.momohub.trade.runtime.TradeClient;
import dev.momohub.vault.runtime.VaultClient;
import dev.momohub.ui.HubScreen;
import dev.momohub.store.runtime.StoreClient;
import dev.momohub.players.runtime.PlayerDisplay;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import dev.momohub.ui.Art;
import dev.momohub.reply.runtime.ReplyClient;
import dev.momohub.soul.SoulEngine;
import dev.momohub.crossbow.runtime.AxShulkersArrowRefill;
import dev.momohub.carpet.CarpetSession;
import dev.momohub.update.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.command.v2.*;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class MomoHub implements ClientModInitializer {
    private static volatile Preferences settings;
    private static Updates updates;
    private static boolean requested;

    @Override public void onInitializeClient() {
        Texts.use((key, fallback) -> net.minecraft.locale.Language.getInstance().getOrDefault(key, fallback));
        Art.preload();
        FabricLoader loader=FabricLoader.getInstance();
        settings=Preferences.load(loader.getConfigDir().resolve("momohub.json"));
        settings.plugins=new dev.momohub.plugin.Plugins(loader.getConfigDir().resolve("momohub-plugins"),loader.getGameDir().resolve("mods"));
        dev.momohub.plugin.Plugins.setLive(settings.plugins);
        IslandScreen.register(settings.plugins);
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(c->settings.plugins.close());
        ClientTickEvents.START_CLIENT_TICK.register(c->
            settings.automation.beginTick(c.level,c.player!=null && c.player.isAlive()?c.player:null));
        ClientPlayConnectionEvents.DISCONNECT.register((handler,c)->settings.automation.reset());
        ReplyClient.configure(settings);
        AxShulkersArrowRefill.configure(settings);
        String game=loader.getModContainer("minecraft").orElseThrow().getMetadata().getVersion().getFriendlyString();
        var engines=loader.getEntrypoints("momohub:soul",SoulEngine.class);
        if(!engines.isEmpty()) {
            settings.camera=engines.getFirst();
            settings.camera.configure(settings.soulOptions(),settings::save);
        } else settings.soulUnavailable=game.startsWith("1.")?t("ui.requires_minecraft_26_1_26_3","需要 Minecraft 26.1–26.4.1"):
            loader.isModLoaded("malilib")?t("ui.free_camera_unavailable_check_versions","相机模块未加载，请检查版本"):t("ui.requires_a_matching_version_of_malilib","需要对应版本的 MaLiLib");
        settings.soulOptions().controlScroll=Keys::controlScroll;
        Keys.configure(settings);
        FlightClient.configure(settings);
        TradeClient.configure(settings);
        VaultClient.configure(settings);
        PlayerDisplay.configure(settings);
        dev.momohub.assist.runtime.AssistClient.configure(settings);
        StoreClient.configure(settings,loader.getConfigDir().resolve("momohub-store"));
        var carpet=new CarpetSession(settings,loader);
        var origin=loader.getModContainer("momohub").orElseThrow().getOrigin();
        var paths=origin.getKind()==net.fabricmc.loader.api.metadata.ModOrigin.Kind.PATH?origin.getPaths():java.util.List.<java.nio.file.Path>of();
        updates=new Updates(paths.size()==1?paths.getFirst():null,loader.getGameDir().resolve("mods"));
        dev.momohub.account.runtime.Accounts.configure(settings, loader.getConfigDir(), updates);
        if(settings.automatic) updates.automatic(true,Mirror.of(settings.mirror));
        ClientCommandRegistrationCallback.EVENT.register((dispatcher,context)->register(dispatcher,()->requested=true));
        ClientPlayConnectionEvents.JOIN.register((handler,sender,client)->settings.plugins.syncOnJoin());
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            boolean playing=ScreenCompat.current(client)==null && client.player!=null && client.isWindowActive();
            var hits=Keys.pressed(client,settings,playing);
            IslandScreen.tick(client,settings.plugins,hits.contains("island"));
            if(playing) {
                int pluginUpdates=settings.plugins.takeUpdateNotice();
                if(pluginUpdates>0 && settings.feedback)
                    ScreenCompat.overlay(client,Component.literal(t("plugin.updates_available","MomoHub · %s 个插件可更新",pluginUpdates)),false);
            }
            if(settings.camera!=null) {
                boolean inWorld=client.level!=null && client.player!=null && client.player.isAlive();
                settings.soulUnavailable=inWorld ? null : t("common.join_world","请先进入世界");
                if(!inWorld && settings.camera.active()) settings.camera.disconnect();
                settings.camera.input(Keys.snapping(),hits.contains("soul.home"),hits.contains("soul.walk"));
            }
            if(requested || hits.contains("hub")) {
                requested=false;
                if(client.player!=null) ScreenCompat.set(client,screen(null));
                return;
            }
            for(String hit:hits) if(hit.startsWith("plugin.")) {
                String id=hit.substring("plugin.".length());
                var definition=settings.plugins.definition(id);
                if(definition==null) continue;
                if(definition.groups().isEmpty()) {
                    settings.plugins.bind(id,!settings.plugins.enabled(id));
                    if(settings.feedback) ScreenCompat.overlay(client,Component.literal(
                        settings.plugins.enabled(id)?t("common.enabled","%s 已启用",definition.name()):
                            t("common.disabled","%s 已关闭",definition.name())),false);
                } else {
                    if(!settings.plugins.enabled(id)) settings.plugins.bind(id,true);
                    if(settings.plugins.enabled(id)) {
                        var view=(HubScreen)screen(null);
                        view.openPlugin(id);
                        ScreenCompat.set(client,view);
                        return;
                    }
                }
            }
            for(String id:hits) for(Feature f:Feature.ALL) if(f.id().equals(id)) {
                boolean on=settings.toggle(id);
                boolean saved=settings.save();
                String unavailable=settings.unavailable(id);
                if(settings.feedback || !saved) ScreenCompat.overlay(client,Component.literal(
                    !saved?t("common.save_failed","MomoHub · 设置保存失败"):unavailable!=null?unavailable:
                        "MomoHub · "+(on?t("common.feature_enabled","%s 已开启",f.name()):t("common.disabled","%s 已关闭",f.name()))+
                            (f.preview()?t("common.preview_tag","（预览）"):"")),false);
            }
            carpet.tick(client.level!=null && client.player!=null && client.player.isAlive() && client.gameMode!=null,ScreenCompat.current(client)!=null);
        });
    }

    public static boolean enabled(Feature feature) {
        return settings!=null && settings.active(feature.id());
    }

    static <S> void register(com.mojang.brigadier.CommandDispatcher<S> dispatcher,Runnable open) {
        var sync=LiteralArgumentBuilder.<S>literal("sync")
            .executes(ctx->StoreClient.sync(settings.store.radius))
            .then(RequiredArgumentBuilder.<S,Integer>argument("radius",IntegerArgumentType.integer(1,128))
                .executes(ctx->StoreClient.sync(IntegerArgumentType.getInteger(ctx,"radius"))));
        dispatcher.register(LiteralArgumentBuilder.<S>literal("momohub")
            .then(LiteralArgumentBuilder.<S>literal("store").then(sync)).executes(ctx->{
            open.run();
            return 1;
        }));
    }

    public static Screen screen(Screen parent) {
        return new HubScreen(parent,settings,updates);
    }
}
