package dev.momohub.camera.movement;

import dev.momohub.camera.camera.CameraState;
import dev.momohub.camera.compat.McCompat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

import static dev.momohub.camera.movement.WalkingPathfinder.Point;

/** Walks the real body using vanilla input and collision, without moving the soul camera. */
public final class BodyWalkController {
    public record Motion(float strafe, float forward, boolean jump) {
        public static final Motion NONE = new Motion(0, 0, false);
    }

    private static List<Point> path = List.of();
    private static int index;
    private static int ticks;
    private static int stuckTicks;
    private static double bestDistance;
    private static float health;
    private static LocalPlayer owner;
    private static ClientLevel level;
    private static final int RANGE = 64;

    private BodyWalkController() {}

    public static void cancel() {
        path = List.of();
        owner = null;
        level = null;
    }

    public static void toggle() {
        Minecraft mc = Minecraft.getInstance();
        if (!path.isEmpty()) {
            stop("cancelled");
            return;
        }
        if (!CameraState.isActive() || mc.player == null || mc.level == null) return;
        LocalPlayer player = mc.player;
        if (!player.onGround() || player.isPassenger() || player.getAbilities().flying
                || player.isInWater() || player.isInLava()) {
            message("unavailable");
            return;
        }
        LocalPlayer camera = CameraState.getCamera();
        Vec3 eye = camera.getEyePosition();
        BlockHitResult hit = mc.level.clip(new ClipContext(eye,
                eye.add(camera.getViewVector(1F).scale(RANGE)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, camera));
        if (hit.getType() != HitResult.Type.BLOCK) {
            message("no_target");
            return;
        }
        WalkingTerrain terrain = new WalkingTerrain(mc.level, player);
        BlockPos block = hit.getBlockPos();
        Point goal = new Point(block.getX(), block.getY() + 1, block.getZ());
        // Prefer standing on the selected block; for walls, use the selected face's adjacent cell.
        if (!terrain.canStand(goal)) {
            BlockPos adjacent = block.relative(hit.getDirection());
            goal = new Point(adjacent.getX(), adjacent.getY(), adjacent.getZ());
        }
        Point start = new Point(player.blockPosition().getX(),
                (int) Math.round(player.getY()), player.blockPosition().getZ());
        List<Point> result = WalkingPathfinder.find(start, goal, terrain, RANGE, 4096);
        if (result.isEmpty()) {
            message("no_path");
            return;
        }
        path = result;
        // Include the start cell so an off-centre body first aligns with the planned corridor.
        index = 0;
        ticks = stuckTicks = 0;
        bestDistance = Double.POSITIVE_INFINITY;
        owner = player;
        level = mc.level;
        health = player.getHealth();
        player.setSprinting(false);
        message("started");
    }

    public static Motion tick() {
        if (path.isEmpty()) return Motion.NONE;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (!CameraState.isActive() || player != owner || mc.level != level || !player.isAlive()
                || player.isPassenger() || player.getAbilities().flying || player.isInWater()
                || player.isInLava() || player.getHealth() < health || McCompat.getScreen(mc) != null) {
            stop("cancelled");
            return Motion.NONE;
        }
        health = player.getHealth();
        if (++ticks > 2400) {
            stop("blocked");
            return Motion.NONE;
        }
        Point target = path.get(index);
        double dx = target.x() + 0.5 - player.getX();
        double dz = target.z() + 0.5 - player.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        double distance = horizontal + Math.abs(target.y() - player.getY());
        if (horizontal < 0.18 && Math.abs(target.y() - player.getY()) < 0.15 && player.onGround()) {
            if (++index >= path.size()) {
                stop("arrived");
                return Motion.NONE;
            }
            bestDistance = Double.POSITIVE_INFINITY;
            stuckTicks = 0;
            return Motion.NONE;
        }
        WalkingTerrain terrain = new WalkingTerrain(level, player);
        if (!terrain.canStand(target) || (index > 0 && !terrain.canPass(path.get(index - 1), target))) {
            stop("blocked");
            return Motion.NONE;
        }
        if (distance < bestDistance - 0.03) {
            bestDistance = distance;
            stuckTicks = 0;
        } else if (++stuckTicks > 60) {
            stop("blocked");
            return Motion.NONE;
        }
        // Express the world direction in body-local axes. SoulFacing may temporarily rotate
        // the body for placement; movement must still follow the same world-space route.
        double yaw = Math.toRadians(player.getYRot());
        double speed = Math.min(1, horizontal / 0.3);
        if (horizontal < 0.01) return Motion.NONE;
        float forward = (float) ((-dx * Math.sin(yaw) + dz * Math.cos(yaw)) / horizontal * speed);
        float strafe = (float) ((dx * Math.cos(yaw) + dz * Math.sin(yaw)) / horizontal * speed);
        return new Motion(strafe, forward, target.y() > player.getY() + 0.5 && player.onGround());
    }

    private static void stop(String reason) {
        cancel();
        message(reason);
    }

    private static void message(String reason) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) player.sendOverlayMessage(Component.translatable("momohub_camera.message.body_walk." + reason));
    }

    private record WalkingTerrain(ClientLevel level, LocalPlayer player) implements WalkingPathfinder.Terrain {
        private BlockPos pos(Point p) { return new BlockPos(p.x(), p.y(), p.z()); }

        private AABB box(Point p) {
            double half = Math.max(0.3, player.getBbWidth() / 2.0);
            return new AABB(p.x() + 0.5 - half, p.y(), p.z() + 0.5 - half,
                    p.x() + 0.5 + half, p.y() + Math.max(1.8, player.getBbHeight()), p.z() + 0.5 + half);
        }

        private boolean safe(BlockPos p) {
            if (!level.hasChunkAt(p)) return false;
            var state = level.getBlockState(p);
            return state.getFluidState().isEmpty() && !state.is(Blocks.FIRE)
                    && !state.is(Blocks.SOUL_FIRE) && !state.is(Blocks.CACTUS)
                    && !state.is(Blocks.MAGMA_BLOCK) && !state.is(Blocks.CAMPFIRE)
                    && !state.is(Blocks.SOUL_CAMPFIRE) && !state.is(Blocks.SWEET_BERRY_BUSH)
                    && !state.is(Blocks.POWDER_SNOW) && !state.is(Blocks.WITHER_ROSE);
        }

        @Override
        public boolean canStand(Point p) {
            BlockPos feet = pos(p);
            if (!safe(feet) || !safe(feet.above()) || !safe(feet.below())) return false;
            AABB body = box(p);
            return level.noCollision(player, body)
                    && !level.noCollision(player, body.move(0, -0.05, 0));
        }

        @Override
        public boolean canPass(Point from, Point to) {
            // Sweep the full body at the higher floor, including headroom for jumping.
            int high = Math.max(from.y(), to.y());
            AABB clearance = box(new Point(from.x(), high, from.z()))
                    .expandTowards(to.x() - from.x(), 0, to.z() - from.z());
            if (from.y() != to.y()) clearance = clearance.expandTowards(0, 0.25, 0);
            return level.noCollision(player, clearance);
        }
    }
}
