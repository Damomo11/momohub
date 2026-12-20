package dev.momohub.ghast.runtime;

import com.google.common.collect.ImmutableList;
import dev.momohub.ghast.DismountWindow;
import dev.momohub.mixin.SeatAccess;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.happyghast.HappyGhast;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;

/** All methods run on the client game thread. Server packets always win. */
public final class DismountPrediction {
    public interface SentInput {
        void momohub$recordSent(Input input);
    }

    private static final Input DISMOUNT = new Input(false, false, false, false, false, true, false);
    private static DismountPrediction pending;
    private static LocalPlayer consumedJump;
    private final LocalPlayer player;
    private final HappyGhast vehicle;
    private final ImmutableList<Entity> seats;
    private final DismountWindow window = new DismountWindow();

    private DismountPrediction(LocalPlayer player, HappyGhast vehicle) {
        this.player = player;
        this.vehicle = vehicle;
        this.seats = ImmutableList.copyOf(vehicle.getPassengers());
    }

    static void begin(LocalPlayer player, HappyGhast ghast) {
        player.connection.send(new ServerboundPlayerInputPacket(DISMOUNT));
        ((SentInput) player).momohub$recordSent(DISMOUNT);
        pending = new DismountPrediction(player, ghast);
        consumedJump = player;
        Vec3 landing = ghast.getDismountLocationForPassenger(player);
        player.stopRiding();
        player.setDeltaMovement(Vec3.ZERO);
        player.setPos(landing);
        player.setOldPosAndRot();
        player.resetFallDistance();
    }

    static void jumpReleased() { consumedJump = null; }

    static void consumeSecondJump(LocalPlayer p) {
        if (p != consumedJump) return;
        Input raw = p.input.keyPresses;
        if (!raw.jump()) return;
        // The dismount press must not also launch the player or toggle creative flight.
        p.input.keyPresses = new Input(raw.forward(), raw.backward(), raw.left(), raw.right(),
            false, raw.shift(), raw.sprint());
    }

    public static boolean deferComparison(LocalPlayer p) {
        return pending != null && pending.player == p && !p.isPassenger() && pending.window.deferComparison();
    }

    public static void passengers(ClientPacketListener connection, int vehicleId) {
        if (pending != null && pending.vehicle.getId() == vehicleId) position(connection);
    }

    public static void position(ClientPacketListener connection) {
        if (pending != null && pending.player.connection == connection) {
            pending.window.confirm();
            pending = null;
        }
    }

    static void tick(LocalPlayer current) {
        if (consumedJump != current || (current != null && current.isPassenger())) consumedJump = null;
        DismountPrediction attempt = pending;
        if (attempt == null) return;
        HappyGhast g = attempt.vehicle;
        if (current != attempt.player || current.isPassenger() || !current.isAlive()
                || !g.isAlive() || current.level() != g.level()) {
            pending = null;
        } else if (attempt.window.expiredThisTick()) {
            pending = null;
            attempt.rollbackIfUnchanged();
        }
    }

    // A plugin can silently reject a dismount. Restore only the exact prior client
    // seat if no server correction, vehicle change or passenger change has arrived.
    private void rollbackIfUnchanged() {
        if (seats.isEmpty() || seats.getFirst() != player || player.distanceToSqr(vehicle) > 64
                || !vehicle.getPassengers().equals(seats.subList(1, seats.size()))) return;
        if (player.startRiding(vehicle, true, false)) {
            // Client startRiding appends a rider. Preserve the other riders' original seats.
            if (seats.size() > 1) ((SeatAccess)vehicle).momohub$restoreSeats(seats);
            vehicle.positionRider(player);
            player.setOldPosAndRot();
        }
    }
}
