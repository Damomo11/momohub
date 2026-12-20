package dev.momohub.ghast.runtime;

import dev.momohub.ghast.FlightPreset;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.happyghast.HappyGhast;

/** Keeps the vehicle-speed check in sync when the server also has MomoHub. */
public final class FlightServer {
    public record Limit(double blocksPerTick) implements CustomPacketPayload {
        public static final Type<Limit> TYPE = new Type<>(Identifier.fromNamespaceAndPath("momohub", "limit"));
        public Type<Limit> type() { return TYPE; }
    }

    private record Session(int vehicle, int tick, double allowance) {}
    private static final WeakHashMap<ServerPlayer, Session> sessions = new WeakHashMap<>();
    private static boolean installed;

    private FlightServer() {}

    public static void install() {
        if (installed) return;
        installed = true;
        PayloadTypeRegistry.serverboundPlay().register(Limit.TYPE,
            ByteBufCodecs.DOUBLE.map(Limit::new, Limit::blocksPerTick));
        ServerPlayNetworking.registerGlobalReceiver(Limit.TYPE, (packet, context) -> receive(packet.blocksPerTick(), context.player()));
    }

    private static void receive(double reported, ServerPlayer player) {
        double allowance = FlightPreset.allowance(reported);
        sessions.remove(player);
        if (player.getVehicle() instanceof HappyGhast g && g.getControllingPassenger() == player
                && allowance > 0) {
            sessions.put(player, new Session(g.getId(), player.tickCount, allowance));
        }
    }

    public static double threshold(ServerPlayer player, double vanilla) {
        Session s = sessions.get(player);
        if (s != null && player.tickCount - s.tick <= 40 && player.getVehicle() instanceof HappyGhast g
                && g.getId() == s.vehicle && g.getControllingPassenger() == player)
            return vanilla + s.allowance;
        return vanilla;
    }
}
