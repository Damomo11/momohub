package dev.momohub.ghast.runtime;

import dev.momohub.platform.ScreenCompat;
import dev.momohub.Preferences;
import dev.momohub.ghast.DismountWindow;
import dev.momohub.ghast.DoubleTapDismountDetector;
import dev.momohub.ghast.FlightMotion;
import dev.momohub.ghast.FlightPreset;
import dev.momohub.ghast.GhastOptions;
import dev.momohub.ghast.GhastVisibility;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.animal.happyghast.HappyGhast;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;

/** 乐魂控制加强的本机主驾驶位操控。增强操控由 MomoHub 的功能开关与快捷键控制。 */
public final class FlightClient {
    private static final DoubleTapDismountDetector taps = new DoubleTapDismountDetector();
    private static Preferences prefs;
    private static HappyGhast active;
    private static FlightMotion velocity = FlightMotion.ZERO;
    private static boolean hintPending, suspended;
    private static double advertised;
    private static int ticks;
    private static boolean registered;

    private FlightClient() {}

    public static void configure(Preferences preferences) {
        prefs = preferences;
        active = null;
        velocity = FlightMotion.ZERO;
        hintPending = false;
        suspended = false;
        advertised = 0;
        ticks = 0;
        taps.reset(false);
        if (!registered) {
            registered = true;
            ClientTickEvents.START_CLIENT_TICK.register(FlightClient::tick);
        }
    }

    private static GhastOptions options() {
        return prefs.ghastOptions();
    }

    private static boolean enabled() {
        return prefs != null && prefs.active("ghast");
    }

    public static boolean hideModel(HappyGhast ghast) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer p = client.player;
        return p != null && prefs != null
            && GhastVisibility.shouldHide(options().hideGhast,
                client.options.getCameraType().isFirstPerson(), p.getVehicle() == ghast, p.getXRot());
    }

    private static HappyGhast driver(LocalPlayer p) {
        return p != null && enabled() && p.getVehicle() instanceof HappyGhast g
            && g.getControllingPassenger() == p ? g : null;
    }

    private static boolean blocked(Minecraft client) {
        return !client.isWindowActive() || ScreenCompat.current(client) != null;
    }

    private static void track(Minecraft client, HappyGhast g) {
        if (active == g && !suspended) return;
        if (active != g) hintPending = g != null && FlightPreset.HINT;
        active = g;
        velocity = FlightMotion.ZERO;
        suspended = false;
        taps.reset(g != null && client.options.keyJump.isDown());
    }

    public static void tick(Minecraft client) {
        if (prefs == null || client == null) return;
        LocalPlayer p = client.player;
        DismountPrediction.tick(p);
        HappyGhast g = driver(p);
        boolean changed = active != g;
        boolean paused = blocked(client);
        if (changed || !paused) track(client, g);
        if (p == null) {
            advertised = 0;
            return;
        }
        if (g != null) {
            if (paused) suspend();
            else if (hintPending) {
                tip(p, Component.translatable("momohub.ghast.tip", client.options.keyJump.getTranslatedKeyMessage()));
                hintPending = false;
            }
        }
        double limit = g == null || paused ? 0
            : FlightPreset.limit(options().alwaysSprint, client.options.keySprint.isDown());
        boolean refresh = ++ticks % 20 == 0;
        if (limit != advertised || (g != null && (changed || refresh))) {
            if (ClientPlayNetworking.canSend(FlightServer.Limit.TYPE)) {
                ClientPlayNetworking.send(new FlightServer.Limit(limit));
                advertised = limit;
            }
        }
    }

    private static void tip(LocalPlayer player, Component text) {
        player.sendOverlayMessage(text);
    }

    public static void suspend() {
        if (active == null) return;
        taps.reset(true);
        suspended = true;
        velocity = FlightMotion.ZERO;
        if (driver(Minecraft.getInstance().player) == active) active.setDeltaMovement(Vec3.ZERO);
    }

    public static void keyChanged(KeyMapping key, boolean down, long atNanos) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.options == null || key != client.options.keyJump) return;
        if (!down) DismountPrediction.jumpReleased();
        LocalPlayer p = client.player;
        HappyGhast g = driver(p);
        if (g == null) return;
        if (blocked(client)) { suspend(); return; }
        track(client, g);
        if (!taps.update(down, atNanos)) return;

        // KeyMapping.setDown runs before the next world tick. Send and predict here.
        active = null;
        hintPending = false;
        velocity = FlightMotion.ZERO;
        g.setDeltaMovement(Vec3.ZERO);
        DismountPrediction.begin(p, g);
    }

    public static void filter(LocalPlayer p) {
        Minecraft client = Minecraft.getInstance();
        if (client.player != p) return;
        DismountPrediction.consumeSecondJump(p);
        if (driver(p) == null) return;
        Input raw = p.input.keyPresses;
        if (blocked(client)) {
            suspend();
            p.input.keyPresses = Input.EMPTY;
        } else if (raw.shift()) {
            p.input.keyPresses = new Input(raw.forward(), raw.backward(), raw.left(), raw.right(),
                raw.jump(), false, raw.sprint());
        }
    }

    private static int axis(KeyMapping positive, KeyMapping negative) {
        return (positive.isDown() ? 1 : 0) - (negative.isDown() ? 1 : 0);
    }

    public static boolean travel(HappyGhast g) {
        Minecraft client = Minecraft.getInstance();
        if (g != driver(client.player) || !g.isLocalInstanceAuthoritative()) return false;
        if (blocked(client)) {
            suspend();
            g.setDeltaMovement(Vec3.ZERO);
            return true;
        }
        track(client, g);
        Options o = client.options;
        velocity = velocity.step(client.player.getYRot(), axis(o.keyUp, o.keyDown),
            axis(o.keyLeft, o.keyRight), axis(o.keyJump, o.keyShift),
            options().alwaysSprint, o.keySprint.isDown());
        Vec3 movement = new Vec3(velocity.x(), velocity.y(), velocity.z());
        g.setDeltaMovement(movement);
        g.move(MoverType.SELF, movement);
        g.resetFallDistance();
        return true;
    }
}
