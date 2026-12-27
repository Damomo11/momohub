package dev.momohub.account.runtime;

import dev.momohub.Preferences;
import dev.momohub.account.AccountStore;
import dev.momohub.platform.ScreenCompat;
import java.nio.file.Path;
import java.util.UUID;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public final class Accounts {
    public interface ServerListLayout {
        void momohub$layoutAccountButton();
    }

    public interface ReconnectScreen {
        void momohub$bindReconnectEvents();
    }

    static Preferences settings;
    static AccountStore store;
    static dev.momohub.update.Updates updates;
    static User offlineUser;
    record Target(ServerAddress address, ServerData server, UUID id) {}
    private static Target pending;
    private static boolean refreshed;

    public static void configure(Preferences prefs, Path config, dev.momohub.update.Updates updater) {
        settings = prefs;
        updates = updater;
        store = new AccountStore(config.resolve("momohub-accounts"));
        ClientPlayConnectionEvents.JOIN.register((listener, sender, client) -> refreshed = false);
        // TSLHub adds its toggle in the default after-init phase, including on resize.
        var layoutPhase = Identifier.fromNamespaceAndPath("momohub", "server_list_layout");
        ScreenEvents.AFTER_INIT.addPhaseOrdering(Event.DEFAULT_PHASE, layoutPhase);
        ScreenEvents.AFTER_INIT.register(layoutPhase, (client, screen, width, height) -> {
            if (screen instanceof ServerListLayout list) list.momohub$layoutAccountButton();
            if (screen instanceof ReconnectScreen disconnected) disconnected.momohub$bindReconnectEvents();
        });
    }

    public static void open(Screen parent) {
        ScreenCompat.set(Minecraft.getInstance(), new AccountScreen(parent, null, null));
    }

    public static void opening(Screen screen) {
        if (screen instanceof TitleScreen || screen instanceof JoinMultiplayerScreen) pending = null;
    }

    public static void connecting(Minecraft client, ServerAddress address, ServerData server, boolean transfer) {
        pending = transfer || server.isRealm() || server.isLan() ? null :
            new Target(address, server, client.getUser().getProfileId());
        refreshed = false;
    }

    public static Reconnect disconnected(Screen screen, Screen parent, Component reason) {
        Target target = pending;
        pending = null;
        Minecraft client = Minecraft.getInstance();
        if (target == null || settings == null || !settings.autoReconnect || !client.allowsMultiplayer()
                || !target.id.equals(client.getUser().getProfileId())) return null;
        boolean expired = Reconnect.invalidSession(reason);
        if (expired && client.getUser() == offlineUser) return null;
        return new Reconnect(screen, parent, target, expired, refreshed);
    }

    static void retry(Screen parent, Target target, boolean didRefresh) {
        Minecraft client = Minecraft.getInstance();
        if (!client.allowsMultiplayer() || !target.id.equals(client.getUser().getProfileId())
                || client.level != null || client.getConnection() != null) return;
        ConnectScreen.startConnecting(parent, client, target.address, target.server, false, null);
        refreshed = didRefresh;
    }
}
