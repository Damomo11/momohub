package dev.momohub.smoke;

import dev.momohub.account.runtime.*;
import java.io.File;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;

/** Synthetic profile and a loopback listener. Run with -Psmoke -PaccountSmoke :runClient. */
public final class ClientCheck implements ClientModInitializer {
    private int ticks;
    private Screen list;
    private volatile int connections;
    private long firstConnection;
    private int lastReconnectSeconds;
    private long countdownChangedAt;

    @Override public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.getOverlay() != null) return;
            switch (++ticks) {
                case 12 -> {
                    if (!(client instanceof ClientSession.Target)) throw new AssertionError("Session hook");
                    list = new JoinMultiplayerScreen(client.screen);
                    client.setScreen(list);
                }
                case 16 -> {
                    if (Boolean.getBoolean("momohub.checkServerHeader")) {
                        checkHeader(list);
                        resize(list, list.width - 95);
                        checkHeader(list);
                        resize(list, list.width + 95);
                        checkHeader(list);
                    }
                }
                case 17 -> {
                    if (Boolean.getBoolean("momohub.checkServerHeader")) {
                        Screenshot.grab(new File("."), "server-header.png", client.getMainRenderTarget(), 1, msg -> {});
                    }
                }
                case 18 -> press(list, "账号管理");
                case 24 -> {
                    if (!(client.screen instanceof AccountScreen)) throw new AssertionError("Account picker");
                    Screenshot.grab(new File("."), "accounts.png", client.getMainRenderTarget(), 1, msg -> {});
                    if (Boolean.getBoolean("momohub.checkServerHeader")) {
                        client.screen.onClose();
                        checkHeader(list);
                        System.out.println("MomoHub server header verified after resizing and reopening");
                        // The layout check closed the account panel. Continue with a synthetic disconnect.
                        installTestProfile(client);
                        ticks = 69;
                    }
                }
                case 25 -> clickPanel(client.screen, 655, 114);
                case 40 -> clickPanel(client.screen, 690, 388);
                case 55 -> {
                    Screenshot.grab(new File("."), "account-add.png", client.getMainRenderTarget(), 1, msg -> {});
                    var text="MomoLocal";
                    for(int cp : text.codePoints().toArray())
                        client.screen.charTyped(new net.minecraft.client.input.CharacterEvent(cp));
                    clickPanel(client.screen, 650, 444);
                }
                case 60 -> {
                    if (!(client.screen instanceof AccountScreen) || !client.getUser().getName().equals("MomoLocal"))
                        throw new AssertionError("Offline account not installed");
                }
                case 65 -> client.screen.onClose();
                case 102 -> installTestProfile(client);
                case 70, 108 -> {
                    if (client.screen != list) throw new AssertionError("Return to list");
                    var server = new ServerData("test", "localhost", ServerData.Type.OTHER);
                    Accounts.connecting(client, ServerAddress.parseString(server.ip), server, false);
                    Component reason = ticks == 70 ? Component.literal("Disconnected") :
                        Component.translatable("disconnect.loginFailedInfo",
                            Component.translatable("disconnect.loginFailedInfo.invalidSession"));
                    client.setScreen(new DisconnectedScreen(list, Component.literal("Test"), reason));
                }
                case 80 -> {
                    button(client.screen, "自动重连");
                    Screenshot.grab(new File("."), "reconnect.png", client.getMainRenderTarget(), 1, msg -> {});
                }
                case 88 -> press(client.screen, "点击取消");
                case 96 -> {
                    if (button(client.screen, "已取消").active) throw new AssertionError("Cancel");
                    client.setScreen(list);
                }
                case 120 -> press(client.screen, "授权后重连");
                case 132 -> {
                    if (!(client.screen instanceof AccountScreen)) throw new AssertionError("Reauthorization");
                    System.out.println(Boolean.getBoolean("momohub.checkServerHeader")
                        ? "MomoHub cancellation and invalid-session fallback verified with Meteor and TSLHub"
                        : "MomoHub account picker, offline switch, cancellation and invalid-session fallback verified");
                    client.setScreen(list);
                    startLoopback(client);
                }
                default -> {
                    if (connections == 1 && client.screen instanceof DisconnectedScreen disconnected) {
                        checkCountdown(disconnected);
                    }
                    if (connections == 2) {
                        if (System.nanoTime() - firstConnection < 9_900_000_000L)
                            throw new AssertionError("Reconnected too early");
                        if (lastReconnectSeconds != 1)
                            throw new AssertionError("Countdown did not reach one second");
                        System.out.println("MomoHub loopback reconnect verified");
                        client.stop();
                    }
                    if (ticks > 560) throw new AssertionError("Reconnect timed out");
                }
            }
        });
    }

    private void checkCountdown(Screen screen) {
        var label = button(screen, "秒后自动重连").getMessage().getString();
        int seconds = Integer.parseInt(label.substring(0, label.indexOf(' ')));
        long now = System.nanoTime();
        if (countdownChangedAt == 0) {
            lastReconnectSeconds = seconds;
            countdownChangedAt = now;
            resize(screen, screen.width - 1);
        } else if (seconds < lastReconnectSeconds) {
            lastReconnectSeconds = seconds;
            countdownChangedAt = now;
            System.out.println("MomoHub reconnect countdown: " + seconds);
        } else if (seconds > lastReconnectSeconds || now - countdownChangedAt > 2_000_000_000L) {
            throw new AssertionError("Reconnect countdown stalled or reset: " + label);
        }
    }

    private static void checkHeader(Screen screen) {
        if (!FabricLoader.getInstance().isModLoaded("flight_console")
                || !FabricLoader.getInstance().isModLoaded("meteor-client"))
            throw new AssertionError("Missing header compatibility fixtures");
        var widgets = screen.children().stream()
            .filter(net.minecraft.client.gui.components.AbstractWidget.class::isInstance)
            .map(net.minecraft.client.gui.components.AbstractWidget.class::cast).toList();
        var accounts = button(screen, "账号管理");
        var toggles = widgets.stream().filter(w -> w.getMessage().getString().startsWith("自动重连")).toList();
        if (toggles.size() != 1) throw new AssertionError("Expected one TSLHub reconnect button: " + toggles.size());
        for (var checked : java.util.List.of(accounts, toggles.getFirst())) {
            for (var other : widgets) {
                if (other != checked && other.visible && checked.getRectangle().overlaps(other.getRectangle()))
                    throw new AssertionError(checked.getMessage().getString() + " overlaps " + other.getMessage().getString());
            }
        }
    }

    private static void resize(Screen screen, int width) {
        screen.resize(width, screen.height);
    }

    private static void installTestProfile(net.minecraft.client.Minecraft client) {
        var id = java.util.UUID.randomUUID();
        var user = new net.minecraft.client.User("TestProfile", id, "0",
            java.util.Optional.empty(), java.util.Optional.empty());
        var api = com.mojang.authlib.minecraft.UserApiService.OFFLINE;
        var profile = new com.mojang.authlib.yggdrasil.ProfileResult(
            new com.mojang.authlib.GameProfile(id, user.getName()));
        var auth = com.mojang.authlib.yggdrasil.YggdrasilAuthenticationService.createOffline(client.getProxy());
        var session = new ClientSession(user, auth, api,
            com.mojang.authlib.minecraft.UserApiService.OFFLINE_PROPERTIES, profile);
        ((ClientSession.Target) client).momohub$install(session);
        if (!client.getGameProfile().id().equals(id)) throw new AssertionError("Profile was not replaced");
    }

    private static void clickPanel(Screen screen,int x,int y) {
        double scale=0.965*Math.min(screen.width/1120.0,screen.height/742.0);
        var event=new MouseButtonEvent(screen.width/2.0+(x-530)*scale,screen.height/2.0+(y-341)*scale,
            new MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT,0));
        if (!screen.mouseClicked(event,false)) throw new AssertionError("Missing panel control at " + x + ", " + y);
        screen.mouseReleased(event);
    }

    private void startLoopback(net.minecraft.client.Minecraft client) {
        try {
            var listener = new java.net.ServerSocket(0, 2, java.net.InetAddress.getByName("127.0.0.1"));
            String address = "127.0.0.1:" + listener.getLocalPort();
            Thread.ofVirtual().start(() -> {
                try (listener) {
                    listener.setSoTimeout(24000);
                    for (int i = 0; i < 2; i++) {
                        try (var socket = listener.accept()) {
                            socket.setSoTimeout(3000);
                            if (socket.getInputStream().read() < 0) throw new AssertionError("No handshake");
                            if (i == 0) firstConnection = System.nanoTime();
                            connections++;
                        }
                    }
                } catch (java.io.IOException e) { throw new AssertionError(e); }
            });
            var data = new ServerData("test", address, ServerData.Type.OTHER);
            ConnectScreen.startConnecting(list, client, ServerAddress.parseString(address), data, false, null);
        } catch (java.io.IOException e) { throw new AssertionError(e); }
    }

    private static Button button(Screen screen, String text) {
        return screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
            .filter(b -> b.getMessage().getString().contains(text)).findFirst()
            .orElseThrow(() -> new AssertionError("Missing button " + text));
    }

    private static void press(Screen screen, String text) {
        Button b = button(screen, text);
        var event = new MouseButtonEvent(b.getX()+4, b.getY()+4,
            new MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT, 0));
        screen.mouseClicked(event, false);
        screen.mouseReleased(event);
    }
}
