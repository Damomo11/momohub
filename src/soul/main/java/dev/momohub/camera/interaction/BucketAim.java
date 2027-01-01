package dev.momohub.camera.interaction;

import dev.momohub.camera.camera.CameraState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Temporarily aims the body at the soul camera's fluid or placement target for bucket use.
 */
public final class BucketAim {
    private BucketAim() {
    }

    public static boolean hasCloserFluidSource(Minecraft client, BlockHitResult blockHit) {
        if (!SoulInteractionHandler.isActive(client) || client.level == null || client.player == null) {
            return false;
        }
        Entity camera = CameraState.getCamera();
        if (camera == null) {
            return false;
        }
        BlockHitResult fluidHit = clipCameraFluid(client.level, camera, client.player);
        if (fluidHit.getType() != HitResult.Type.BLOCK || fluidHit.getBlockPos().equals(blockHit.getBlockPos())) {
            return false;
        }
        if (!(client.level.getBlockState(fluidHit.getBlockPos()).getBlock() instanceof BucketPickup)) {
            return false;
        }
        Vec3 cameraEye = camera.getEyePosition();
        return cameraEye.distanceToSqr(fluidHit.getLocation()) < cameraEye.distanceToSqr(blockHit.getLocation());
    }

    public static boolean aim(Minecraft client, InteractionHand hand, BucketItem bucket) {
        if (SoulFacing.isApplied() || client.level == null || client.player == null || client.player.connection == null) {
            return false;
        }

        LocalPlayer player = client.player;
        ClientLevel level = client.level;
        Entity camera = CameraState.getCamera();
        if (camera == null) {
            return false;
        }

        boolean collectFluid = bucket == Items.BUCKET;
        ClipContext.Fluid fluidHandling = collectFluid ? ClipContext.Fluid.SOURCE_ONLY : ClipContext.Fluid.NONE;
        BlockHitResult target;
        if (collectFluid) {
            // Crosshair hitResult ignores fluids; trace source fluids from the soul camera.
            target = clipCameraFluid(level, camera, player);
        } else if (client.hitResult instanceof BlockHitResult hitResult) {
            target = hitResult;
        } else {
            return false;
        }

        if (target.getType() != HitResult.Type.BLOCK) {
            return false;
        }

        BlockPos targetPos = target.getBlockPos();
        if (InteractionGuard.isOutsideSoulBlockRange(targetPos, false)) {
            return false;
        }

        BlockState targetState = level.getBlockState(targetPos);
        if (collectFluid && !(targetState.getBlock() instanceof BucketPickup)) {
            return false;
        }

        Vec3 eye = player.getEyePosition();
        double bodyRange = player.blockInteractionRange();

        if (collectFluid) {
            float[] angles = findAimForPickup(level, player, eye, bodyRange, target);
            if (angles == null) {
                return false;
            }
            SoulFacing.begin(client, angles[0], angles[1]);
            return true;
        }

        ItemStack stack = player.getItemInHand(hand);
        Fluid content = bucket.getContent();
        boolean sneaking = player.isShiftKeyDown() || SoulSneak.shouldSneakPlace(client);
        boolean waterlogTarget = !sneaking
                && content == Fluids.WATER
                && targetState.getBlock() instanceof LiquidBlockContainer container
                && canPlace(container, player, level, targetPos, targetState, content);

        Direction targetSide = target.getDirection();
        float[] angles = findAimForPlaceFace(
                level, player, eye, bodyRange, targetPos, targetSide, target.getLocation(), waterlogTarget
        );
        if (angles == null && !waterlogTarget) {
            angles = findEquivalentPlacementAim(
                    level, player, stack, content, sneaking, eye, bodyRange,
                    targetPos, targetPos.relative(targetSide)
            );
        }
        if (angles == null) {
            return false;
        }

        SoulFacing.begin(client, angles[0], angles[1]);
        return true;
    }

    private static BlockHitResult clipCameraFluid(ClientLevel level, Entity camera, LocalPlayer player) {
        Vec3 cameraEye = camera.getEyePosition();
        double cameraRange = camera instanceof LocalPlayer lp ? lp.blockInteractionRange() : player.blockInteractionRange();
        return level.clip(new ClipContext(
                cameraEye,
                cameraEye.add(camera.getViewVector(1.0F).scale(cameraRange)),
                ClipContext.Block.OUTLINE,
                ClipContext.Fluid.SOURCE_ONLY,
                camera
        ));
    }

    private static float[] findAimForPickup(
            ClientLevel level,
            LocalPlayer player,
            Vec3 eye,
            double bodyRange,
            BlockHitResult target
    ) {
        BlockPos pos = target.getBlockPos();
        Predicate<BlockHitResult> validator = hit ->
                hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(pos);

        float[] exact = tryAimPoint(level, player, eye, target.getLocation(), bodyRange, ClipContext.Fluid.SOURCE_ONLY, validator);
        if (exact != null) {
            return exact;
        }

        AABB box = getFluidOrBlockBox(level, pos);
        List<Vec3> candidates = new ArrayList<>();
        // Try the clicked face first, then UP (clears neighboring flat water surfaces), then other exposed faces.
        addExposedFaceCandidates(candidates, eye, box, target.getDirection(), true);
        if (target.getDirection() != Direction.UP) {
            addExposedFaceCandidates(candidates, eye, box, Direction.UP, true);
        }
        for (Direction dir : Direction.values()) {
            if (dir != target.getDirection() && dir != Direction.UP) {
                addExposedFaceCandidates(candidates, eye, box, dir, true);
            }
        }
        candidates.add(box.getCenter());

        for (Vec3 point : candidates) {
            float[] angles = tryAimPoint(level, player, eye, point, bodyRange, ClipContext.Fluid.SOURCE_ONLY, validator);
            if (angles != null) {
                return angles;
            }
        }
        return null;
    }

    private static float[] findAimForPlaceFace(
            ClientLevel level,
            LocalPlayer player,
            Vec3 eye,
            double bodyRange,
            BlockPos pos,
            Direction side,
            Vec3 exactHit,
            boolean anyFaceAllowed
    ) {
        Predicate<BlockHitResult> validator = hit ->
                hit.getType() == HitResult.Type.BLOCK
                        && hit.getBlockPos().equals(pos)
                        && (anyFaceAllowed || hit.getDirection() == side);

        if (exactHit != null) {
            float[] exact = tryAimPoint(level, player, eye, exactHit, bodyRange, ClipContext.Fluid.NONE, validator);
            if (exact != null) {
                return exact;
            }
        }

        AABB box = getOutlineBox(level, pos);
        List<Vec3> candidates = new ArrayList<>();
        // Sample points directly on the target face without pushing 0.01 inward, avoiding grazing side-face hits.
        addFaceCandidates(candidates, box, side, false);
        if (anyFaceAllowed) {
            for (Direction dir : Direction.values()) {
                if (dir != side) {
                    addExposedFaceCandidates(candidates, eye, box, dir, false);
                }
            }
        }

        for (Vec3 point : candidates) {
            float[] angles = tryAimPoint(level, player, eye, point, bodyRange, ClipContext.Fluid.NONE, validator);
            if (angles != null) {
                return angles;
            }
        }
        return null;
    }

    private static float[] findEquivalentPlacementAim(
            ClientLevel level,
            LocalPlayer player,
            ItemStack stack,
            Fluid content,
            boolean sneaking,
            Vec3 eye,
            double bodyRange,
            BlockPos originalPos,
            BlockPos destPos
    ) {
        if (!level.getBlockState(destPos).canBeReplaced(content)) {
            return null;
        }
        for (Direction dir : Direction.values()) {
            BlockPos supportPos = destPos.relative(dir);
            if (supportPos.equals(originalPos)) {
                continue;
            }
            BlockState supportState = level.getBlockState(supportPos);
            if (supportState.getShape(level, supportPos).isEmpty()) {
                continue;
            }
            if (!sneaking
                    && content == Fluids.WATER
                    && supportState.getBlock() instanceof LiquidBlockContainer container
                    && canPlace(container, player, level, supportPos, supportState, content)) {
                continue;
            }
            Direction supportFace = dir.getOpposite();
            if (!level.mayInteract(player, supportPos) || !player.mayUseItemAt(destPos, supportFace, stack)) {
                continue;
            }
            float[] angles = findAimForPlaceFace(
                    level, player, eye, bodyRange, supportPos, supportFace, null, false
            );
            if (angles != null) {
                return angles;
            }
        }
        return null;
    }

    private static float[] tryAimPoint(
            ClientLevel level,
            LocalPlayer player,
            Vec3 eye,
            Vec3 aimPoint,
            double bodyRange,
            ClipContext.Fluid fluidHandling,
            Predicate<BlockHitResult> validator
    ) {
        if (aimPoint.distanceToSqr(eye) < 1.0E-8D) {
            return null;
        }
        float[] angles = lookAngles(eye, aimPoint);
        Vec3 view = Vec3.directionFromRotation(angles[1], angles[0]);
        BlockHitResult bodyHit = level.clip(new ClipContext(
                eye,
                eye.add(view.scale(bodyRange)),
                ClipContext.Block.OUTLINE,
                fluidHandling,
                player
        ));
        return validator.test(bodyHit) ? angles : null;
    }

    private static AABB getFluidOrBlockBox(ClientLevel level, BlockPos pos) {
        VoxelShape fluidShape = level.getFluidState(pos).getShape(level, pos);
        if (!fluidShape.isEmpty()) {
            return fluidShape.bounds().move(pos);
        }
        return getOutlineBox(level, pos);
    }

    private static AABB getOutlineBox(ClientLevel level, BlockPos pos) {
        VoxelShape shape = level.getBlockState(pos).getShape(level, pos);
        if (!shape.isEmpty()) {
            return shape.bounds().move(pos);
        }
        return new AABB(pos);
    }

    private static void addExposedFaceCandidates(
            List<Vec3> out,
            Vec3 eye,
            AABB box,
            Direction face,
            boolean insetSlightly
    ) {
        Vec3 center = facePoint(box, face, 0.5D, 0.5D, insetSlightly);
        Vec3 toEye = eye.subtract(center);
        double normalDot = toEye.x * face.getStepX() + toEye.y * face.getStepY() + toEye.z * face.getStepZ();
        if (normalDot <= 0.0D) {
            return;
        }
        addFaceCandidates(out, box, face, insetSlightly);
    }

    private static void addFaceCandidates(List<Vec3> out, AABB box, Direction face, boolean insetSlightly) {
        double[] uv = {0.5D, 0.2D, 0.8D};
        out.add(facePoint(box, face, 0.5D, 0.5D, insetSlightly));
        for (double u : uv) {
            for (double v : uv) {
                if (u == 0.5D && v == 0.5D) {
                    continue;
                }
                out.add(facePoint(box, face, u, v, insetSlightly));
            }
        }
    }

    private static Vec3 facePoint(AABB box, Direction face, double u, double v, boolean insetSlightly) {
        double eps = insetSlightly ? 0.002D : 0.0D;
        double x = switch (face.getAxis()) {
            case X -> face.getAxisDirection() == Direction.AxisDirection.POSITIVE
                    ? box.maxX - eps
                    : box.minX + eps;
            case Y, Z -> Mth.lerp(u, box.minX, box.maxX);
        };
        double y = switch (face.getAxis()) {
            case Y -> face.getAxisDirection() == Direction.AxisDirection.POSITIVE
                    ? box.maxY - eps
                    : box.minY + eps;
            case X -> Mth.lerp(u, box.minY, box.maxY);
            case Z -> Mth.lerp(v, box.minY, box.maxY);
        };
        double z = switch (face.getAxis()) {
            case Z -> face.getAxisDirection() == Direction.AxisDirection.POSITIVE
                    ? box.maxZ - eps
                    : box.minZ + eps;
            case X, Y -> Mth.lerp(v, box.minZ, box.maxZ);
        };
        return new Vec3(x, y, z);
    }

    private static float[] lookAngles(Vec3 from, Vec3 to) {
        Vec3 direction = to.subtract(from);
        double horizontal = Math.sqrt(direction.x * direction.x + direction.z * direction.z);
        float yaw = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-direction.x, direction.z)));
        float pitch = Math.clamp((float) -Math.toDegrees(Math.atan2(direction.y, horizontal)), -90.0F, 90.0F);
        return new float[]{yaw, pitch};
    }
    private static boolean canPlace(LiquidBlockContainer container, LocalPlayer player, ClientLevel level,
                                    BlockPos pos, BlockState state, Fluid fluid) {
        return dev.momohub.camera.compat.McCompat.MC264
                ? dev.momohub.v264.CameraCompat.canPlace(container, player, level, pos, state, fluid)
                : container.canPlaceLiquid(player, level, pos, state, fluid);
    }
}
