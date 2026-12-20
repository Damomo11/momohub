package dev.momohub.camera.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.momohub.camera.camera.CameraState;
import dev.momohub.camera.config.Configs;
import dev.momohub.camera.interaction.BucketAim;
import dev.momohub.camera.interaction.ClickRateLimiter;
import dev.momohub.camera.interaction.ContainerPreview;
import dev.momohub.camera.interaction.InteractionGuard;
import dev.momohub.camera.interaction.PlacementEncoder;
import dev.momohub.camera.interaction.SoulInteractionHandler;
import dev.momohub.camera.interaction.SoulSneak;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
public abstract class MixinMultiPlayerGameMode {

    @Inject(method = "hasExperience", at = @At("HEAD"), cancellable = true, require = 0)
    private void momohub_camera$hideExpLevel(CallbackInfoReturnable<Boolean> cir) {
        if (CameraState.isActive() && !Configs.options.showStatusBars) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "destroyBlock", at = @At("HEAD"), cancellable = true)
    private void momohub_camera$guardDestroy(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (InteractionGuard.shouldBlockClicks() || InteractionGuard.isOutsideSoulBlockRange(pos, true)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "startDestroyBlock", at = @At("HEAD"), cancellable = true)
    private void momohub_camera$guardStartDestroy(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
        if (InteractionGuard.shouldBlockClicks()
                || InteractionGuard.isOutsideSoulBlockRange(pos, true)
                || !ClickRateLimiter.allowBreak(Minecraft.getInstance().player)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "continueDestroyBlock", at = @At("HEAD"), cancellable = true)
    private void momohub_camera$guardContinueDestroy(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
        if (InteractionGuard.shouldBlockClicks() || InteractionGuard.isOutsideSoulBlockRange(pos, true)) {
            ((MultiPlayerGameMode) (Object) this).stopDestroyBlock();
            cir.setReturnValue(false);
        }
    }

    @WrapMethod(method = "useItemOn")
    private InteractionResult momohub_camera$wrapUseItemOn(
            LocalPlayer player,
            InteractionHand hand,
            BlockHitResult hit,
            Operation<InteractionResult> original
    ) {
        if (InteractionGuard.shouldBlockClicks()) {
            return InteractionResult.PASS;
        }
        Minecraft client = Minecraft.getInstance();
        boolean isBucket = player.getItemInHand(hand).getItem() instanceof BucketItem;
        if (player.getItemInHand(hand).is(Items.BUCKET) && BucketAim.hasCloserFluidSource(client, hit)) {
            return InteractionResult.PASS;
        }
        if (ContainerPreview.tryOpenReadOnly(client, player, hit)) {
            return InteractionResult.CONSUME;
        }
        if (InteractionGuard.isOutsideSoulBlockRange(hit.getBlockPos(), false)) {
            return isBucket ? InteractionResult.PASS : InteractionResult.FAIL;
        }
        if (!ClickRateLimiter.allowPlace(player)) {
            return InteractionResult.FAIL;
        }

        SoulInteractionHandler.beginBlockUse(client);
        try {
            BlockHitResult encodedHit = PlacementEncoder.encode(client, hand, hit);
            InteractionResult result = original.call(player, hand, encodedHit);
            if (result.consumesAction()) {
                ClickRateLimiter.markPlaced(player);
            }
            return result;
        } finally {
            SoulInteractionHandler.endUse(client);
        }
    }

    @WrapMethod(method = "useItem")
    private InteractionResult momohub_camera$wrapUseItem(
            Player player,
            InteractionHand hand,
            Operation<InteractionResult> original
    ) {
        if (InteractionGuard.shouldBlockClicks()) {
            return InteractionResult.PASS;
        }
        Minecraft client = Minecraft.getInstance();
        if (!SoulInteractionHandler.beginItemUse(client, hand)) {
            return InteractionResult.FAIL;
        }
        try {
            return original.call(player, hand);
        } finally {
            SoulInteractionHandler.endUse(client);
        }
    }

    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void momohub_camera$guardAttack(Player player, Entity target, CallbackInfo ci) {
        if (CameraState.isActive()
                && (!Configs.options.entityInteract
                || InteractionGuard.isOutsideSoulEntityRange(target))) {
            ci.cancel();
        }
    }

    @ModifyArg(
            method = "interact",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/network/protocol/game/ServerboundInteractPacket;<init>(ILnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/Vec3;Z)V"
            ),
            index = 3
    )
    private boolean momohub_camera$useSoulSneakingForEntityInteract(boolean originalSneaking) {
        return SoulSneak.resolveEntitySneaking(Minecraft.getInstance(), originalSneaking);
    }

    @WrapMethod(method = "interact")
    private InteractionResult momohub_camera$wrapInteract(
            Player player,
            Entity target,
            EntityHitResult hit,
            InteractionHand hand,
            Operation<InteractionResult> original
    ) {
        if (CameraState.isActive()
                && (!Configs.options.entityInteract
                || InteractionGuard.isOutsideSoulEntityRange(target))) {
            return InteractionResult.PASS;
        }
        return SoulSneak.wrapEntityUse(
                Minecraft.getInstance(),
                () -> original.call(player, target, hit, hand)
        );
    }
}
