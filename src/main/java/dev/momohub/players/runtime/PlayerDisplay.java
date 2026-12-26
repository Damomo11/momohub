package dev.momohub.players.runtime;

import dev.momohub.platform.ScreenCompat;
import dev.momohub.Preferences;
import dev.momohub.players.PlayerOptions;
import dev.momohub.players.PlayerOptions.Slot;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;

public final class PlayerDisplay {
    private static Preferences prefs;
    private static int target = -1;
    // Only collect players that vanilla actually rendered with a visible name this frame.
    private static final Map<Integer, Anchor> pending = new HashMap<>();
    record Anchor(int id, Vec3 position, double distanceSq) {}

    private PlayerDisplay() {}

    public static void configure(Preferences preferences) {
        prefs = preferences;
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("momohub", "player_labels"), (g, delta) -> {
            if (pending.isEmpty()) return;
            var options = activeOptions();
            if (options != null) PlayerLabels.draw(g, pending.values(), options);
            pending.clear();
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            var options = activeOptions();
            pending.clear();
            target = options != null && !options.showAll && options.showDetails(true) ? pick(client) : -1;
        });
    }

    public static PlayerOptions activeOptions() {
        return prefs != null && prefs.active("players") ? prefs.players : null;
    }

    // Vanilla picking stops at interaction reach. Extend just the display ray to name-tag range.
    private static int pick(Minecraft client) {
        if (client.level == null || client.player == null) return -1;
        if (client.crosshairPickEntity != null) return client.crosshairPickEntity.getId();
        var renderer = client.gameRenderer;
        var camera = ScreenCompat.camera(renderer);
        if (!camera.isInitialized()) return -1;
        var start = camera.position();
        var forward = camera.forwardVector();
        var end = start.add(forward.x() * 64, forward.y() * 64, forward.z() * 64);
        int nearest = -1;
        for (var player : client.level.players()) {
            if (player == client.player || !player.isAlive() || player.isInvisibleTo(client.player)) continue;
            var hit = player.getBoundingBox().clip(start, end);
            if (hit.isPresent()) {
                end = hit.get();
                nearest = player.getId();
            }
        }
        if (nearest == -1) return -1;
        var block = client.level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER,
            ClipContext.Fluid.NONE, client.player));
        return block.getType() == HitResult.Type.MISS ? nearest : -1;
    }

    public static void extract(Avatar avatar, AvatarRenderState state) {
        var options = activeOptions();
        if (options == null || !(avatar instanceof Player player)) return;
        var local = Minecraft.getInstance().player;
        // Respect vanilla name visibility, including invisible players and hidden HUD.
        boolean show = local != null && local != player && state.nameTag != null && state.nameTagAttachment != null
            && !state.isInvisibleToPlayer && options.showDetails(player.getId() == target);
        if (options.hideId) {
            state.nameTag = null;
            state.scoreText = null;
        }
        hideEquipment(state, options);
        if (show) {
            double extra = (state.nameTag == null ? 0 : 0.28) + (state.scoreText == null ? 0 : 0.27)
                + (state.showExtraEars ? 0.25 : 0);
            Vec3 position = state.nameTagAttachment.add(state.x, state.y + 0.28 + extra, state.z);
            pending.put(player.getId(), new Anchor(player.getId(), position, state.distanceToCameraSq));
        }
    }

    // Only mutate the extracted frame. Inventory, attributes and the data used by labels stay intact.
    private static void hideEquipment(AvatarRenderState state, PlayerOptions options) {
        if (options.hidden.isEmpty()) return;
        if (options.hidden.contains(Slot.HEAD)) {
            state.headEquipment = ItemStack.EMPTY;
            state.headItem.clear();
            state.wornHeadType = null;
            state.wornHeadProfile = null;
        }
        if (options.hidden.contains(Slot.CHEST)) state.chestEquipment = ItemStack.EMPTY;
        if (options.hidden.contains(Slot.LEGS)) state.legsEquipment = ItemStack.EMPTY;
        if (options.hidden.contains(Slot.FEET)) state.feetEquipment = ItemStack.EMPTY;
        if (options.hideHand(state.mainArm == HumanoidArm.RIGHT)) {
            state.rightHandItemState.clear();
            state.rightHandItemStack = ItemStack.EMPTY;
        }
        if (options.hideHand(state.mainArm == HumanoidArm.LEFT)) {
            state.leftHandItemState.clear();
            state.leftHandItemStack = ItemStack.EMPTY;
        }
        if (state.isUsingItem && options.hideHand(state.useItemHand == InteractionHand.MAIN_HAND))
            state.heldOnHead.clear();
    }
}
