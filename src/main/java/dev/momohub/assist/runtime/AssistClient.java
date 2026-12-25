package dev.momohub.assist.runtime;

import dev.momohub.Preferences;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

public final class AssistClient {
    private static Preferences prefs;
    private static BeaconBuild build;
    private static BeaconBuild preview;
    private static boolean latched;
    private static BlockPos lastCenter;
    private static ClientLevel lastWorld;

    public static void configure(Preferences settings) {
        prefs=settings;
        ClientTickEvents.END_CLIENT_TICK.register(AssistClient::tick);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("momohub","beacon_preview"),(g,delta)->{
            if(preview!=null) BeaconOverlay.draw(Minecraft.getInstance(),g,preview,preview==build);
        });
    }

    private static boolean playing(Minecraft client) {
        var player=client.player;
        return prefs!=null && player!=null && client.level!=null && client.gameMode!=null
            && player.isAlive() && !player.isSpectator() && !prefs.active("soul")
            && client.screen==null && client.isWindowActive() && !client.isPaused()
            && player.containerMenu==player.inventoryMenu && player.inventoryMenu.getCarried().isEmpty();
    }

    private static BlockPos aim(Minecraft client) {
        if(client.player.isShiftKeyDown() || !(client.hitResult instanceof BlockHitResult hit)
            || hit.getType()!=HitResult.Type.BLOCK || client.level.getBlockState(hit.getBlockPos()).is(Blocks.BEACON))
            return null;
        var pos=hit.getBlockPos();
        // Once the middle is covered, pointing at its new top resumes the original footprint.
        if(lastCenter!=null && lastWorld==client.level && pos.getX()==lastCenter.getX() && pos.getZ()==lastCenter.getZ()
            && pos.getY()>=lastCenter.getY() && pos.getY()<lastCenter.getY()+4
            && client.level.getBlockState(pos).is(BlockTags.BEACON_BASE_BLOCKS)) return lastCenter;
        return pos.above();
    }

    public static boolean startDeployment(Minecraft client) {
        if(!playing(client) || !prefs.active("beacon") || !client.player.getMainHandItem().is(Items.BEACON)) return false;
        if(build!=null || latched) return true;
        var center=aim(client);
        if(center==null) return false;
        latched=true;
        preview=new BeaconBuild(client,center);
        if(preview.inspect()) {
            build=preview;
            lastCenter=center;
            lastWorld=client.level;
        }
        return true;
    }

    public static void confirm(BlockPos pos,BlockState state) {
        if(build!=null) build.confirm(pos,state);
    }

    private static void tick(Minecraft client) {
        if(!client.options.keyUse.isDown()) latched=false;
        var player=client.player;
        preview=null;
        if(lastWorld!=client.level) {
            lastWorld=null;
            lastCenter=null;
        }
        if(build!=null && (build.owner!=player || build.world!=client.level || !player.isAlive()
            || player.isSpectator() || !prefs.active("beacon") || prefs.active("soul"))) build=null;
        if(!playing(client)) return;
        // The starting tick already counts as one locally. Wait for ten full tick intervals
        // before sending release. Vanilla restarts use while the key stays down.
        if(prefs.active("trident") && client.options.keyUse.isDown() && player.isUsingItem()
            && player.getUseItem().is(Items.TRIDENT) && player.getTicksUsingItem()>TridentItem.THROW_THRESHOLD_TIME
            && player.isInWaterOrRain() && EnchantmentHelper.getTridentSpinAttackStrength(player.getUseItem(),player)>0)
            client.gameMode.releaseUsingItem(player);

        if(!prefs.active("beacon")) return;
        if(build!=null) {
            preview=build;
            String message=build.advance(client);
            if(message!=null) {
                client.gui.setOverlayMessage(Component.literal(message),false);
                preview=build=null;
                latched=client.options.keyUse.isDown();
            }
        } else if(player.getMainHandItem().is(Items.BEACON)) {
            var center=aim(client);
            if(center!=null) {
                preview=new BeaconBuild(client,center);
                preview.inspect();
            }
        }
    }
}
