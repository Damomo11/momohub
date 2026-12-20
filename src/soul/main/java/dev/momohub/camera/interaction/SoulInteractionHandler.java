package dev.momohub.camera.interaction;

import dev.momohub.camera.camera.CameraState;
import dev.momohub.camera.enums.CrosshairSource;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BucketItem;

/**
 * Facade coordinating soul-camera facing, sneak passthrough, bucket aim, and rate limiting.
 */
public final class SoulInteractionHandler {
    private SoulInteractionHandler() {
    }

    public static boolean isActive(Minecraft client) {
        return client != null
                && client.player != null
                && CameraState.isActive()
                && InteractionGuard.source() == CrosshairSource.SOUL;
    }

    public static void beginBlockUse(Minecraft client) {
        SoulFacing.beginFromCamera(client);
        SoulSneak.beginForUse(client);
    }

    public static boolean beginItemUse(Minecraft client, InteractionHand hand) {
        if (isActive(client) && client.player.getItemInHand(hand).getItem() instanceof BucketItem bucket) {
            if (!BucketAim.aim(client, hand, bucket)) {
                return false;
            }
        } else {
            SoulFacing.beginFromCamera(client);
        }
        SoulSneak.beginForUse(client);
        return true;
    }

    public static void endUse(Minecraft client) {
        SoulSneak.end(client);
        SoulFacing.end(client);
    }

    public static void tick(Minecraft client) {
        SoulFacing.tick(client);
    }

    public static void reset() {
        SoulFacing.reset();
        SoulSneak.reset();
        ClickRateLimiter.reset();
    }
}
