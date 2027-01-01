package dev.momohub.camera.interaction;

import dev.momohub.camera.config.Configs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;

public final class ReachHelper {
    private static final Minecraft MC = Minecraft.getInstance();
    public static final int VANILLA_ATTRIBUTE_MAX = 64;
    private static int requestedValue = -1;
    private static int requestedEntityValue = -1;
    private static LocalPlayer requestedFor;

    private ReachHelper() {
    }

    public static void tick() {
        LocalPlayer player = MC.player;
        if (!dev.momohub.camera.camera.CameraState.isActive() || player == null || !MC.hasSingleplayerServer()) {
            reset();
            return;
        }
        if (Configs.options.autoReach || !Configs.options.autoRaiseReach) {
            reset();
            return;
        }
        double wantedBlock = Math.max(
                (Configs.options.place / 2.0),
                (Configs.options.destroy / 2.0)
        );
        double wantedEntity = (Configs.options.entity / 2.0);
        if (player != requestedFor) {
            requestedFor = player;
            requestedValue = -1;
            requestedEntityValue = -1;
        }
        requestRaise(Attributes.BLOCK_INTERACTION_RANGE, (int) Math.ceil(wantedBlock), true);
        requestRaise(Attributes.ENTITY_INTERACTION_RANGE, (int) Math.ceil(wantedEntity), false);
    }

    private static void requestRaise(Holder<Attribute> attribute, int target, boolean isBlockRange) {
        LocalPlayer player = MC.player;
        if (player == null) {
            return;
        }
        target = Math.min(VANILLA_ATTRIBUTE_MAX, Math.max(target, 1));
        AttributeInstance attr = player.getAttribute(attribute);
        if (attr == null || attr.getBaseValue() >= target) {
            return;
        }
        int lastRequested = isBlockRange ? requestedValue : requestedEntityValue;
        if (lastRequested == target) {
            return;
        }
        if (dev.momohub.camera.compat.McCompat.MC264
                ? !dev.momohub.v264.CameraCompat.hasAttributeCommand(player.connection)
                : player.connection.getCommands().getRoot().getChild("attribute") == null) {
            return;
        }
        if (isBlockRange) {
            requestedValue = target;
        } else {
            requestedEntityValue = target;
        }
        String id = isBlockRange ? "minecraft:block_interaction_range" : "minecraft:entity_interaction_range";
        player.connection.sendCommand("attribute @s " + id + " base set " + target);
    }

    private static void reset() {
        requestedValue = -1;
        requestedEntityValue = -1;
        requestedFor = null;
    }
}
