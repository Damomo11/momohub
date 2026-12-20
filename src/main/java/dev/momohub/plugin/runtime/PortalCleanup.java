package dev.momohub.plugin.runtime;

import dev.momohub.plugin.Plugins;
import dev.momohub.vault.runtime.VaultClient;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Client-side portal frame selection and ordinary mining interactions. */
public final class PortalCleanup {
    private static final int MAX_SELECTION=256;
    private static final int RED=0xFFFF484F;
    private static final Map<BlockPos,Target> selected=new LinkedHashMap<>();
    private static Plugins plugins;
    private static ClientLevel world;
    private static String enabledId;
    private static boolean captured;
    private static Brush brush;
    private static BlockPos mining;
    private static int miningSlot=-1;

    private enum Brush { ADD, REMOVE }
    private static final class Target {
        int clearTicks;
        boolean tapped;
    }

    private PortalCleanup() {}

    public static void configure(Plugins manager) {
        plugins=manager;
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("momohub","portal_selection"),(graphics,delta)->{
            var client=Minecraft.getInstance();
            if(world!=client.level || selected.isEmpty() || !playing(client)) return;
            var feature=plugins.portalFeature();
            if(feature==null || !feature.id().equals(enabledId)) return;
            if(brush!=null) brushAt(aimed(client,feature.options().range()));
            var visible=new ArrayList<BlockPos>();
            for(BlockPos pos:selected.keySet())
                if(loaded(world,pos) && obsidian(world,pos)) visible.add(pos);
            if(!visible.isEmpty()) VaultClient.drawBlockOutlines(graphics,client.gameRenderer,visible,RED);
        });
    }

    public static boolean middle(Minecraft client,boolean pressed) {
        if(!pressed) {
            boolean consumed=captured;
            captured=false;
            brush=null;
            return consumed;
        }
        var feature=plugins==null?null:plugins.portalFeature();
        if(feature==null || !playing(client)) return false;
        syncContext(client,feature);
        BlockPos pos=aimed(client,feature.options().range());
        if(pos==null) return false;
        stopMining(client);
        captured=true;
        brush=selected.containsKey(pos)?Brush.REMOVE:Brush.ADD;
        brushAt(pos);
        return true;
    }

    private static void brushAt(BlockPos pos) {
        if(pos==null) return;
        if(brush==Brush.REMOVE) selected.remove(pos);
        else if(brush==Brush.ADD && selected.size()<MAX_SELECTION) selected.computeIfAbsent(pos,p->new Target());
    }

    private static boolean playing(Minecraft client) {
        return client.level!=null && client.player!=null && client.gameMode!=null && client.player.isAlive()
            && client.screen==null && client.isWindowActive() && client.mouseHandler.isMouseGrabbed();
    }

    private static BlockPos aimed(Minecraft client,int rangeTenths) {
        if(client.hitResult instanceof BlockHitResult hit && hit.getType()==HitResult.Type.BLOCK) {
            BlockPos pos=hit.getBlockPos();
            if(obsidian(client.level,pos) && inRange(client,pos,rangeTenths)) return pos.immutable();
        }
        return null;
    }

    public static boolean ownsMining(Minecraft client,boolean manualAttack) {
        if(mining==null) return false;
        if(manualAttack || client.options.keyAttack.isDown()) {
            // Hand ownership back to vanilla without aborting the player's new attack.
            mining=null;
            miningSlot=-1;
            return false;
        }
        return playing(client) && client.level==world && plugins.portalFeature()!=null;
    }

    public static void tick(Minecraft client) {
        var feature=plugins.portalFeature();
        syncContext(client,feature);
        if(world==null || feature==null || selected.isEmpty()) {
            stopMining(client);
            return;
        }
        Iterator<Map.Entry<BlockPos,Target>> it=selected.entrySet().iterator();
        while(it.hasNext()) {
            BlockPos pos=it.next().getKey();
            if(loaded(world,pos) && !obsidian(world,pos)) it.remove();
        }
        if(!playing(client) || client.player.isUsingItem() || client.options.keyAttack.isDown()) {
            brush=null;
            if(!client.options.keyAttack.isDown()) stopMining(client);
            return;
        }
        var options=feature.options();
        if(captured) {
            brushAt(aimed(client,options.range()));
            return;
        }

        BlockHitResult hit=null;
        for(var entry:selected.entrySet()) {
            BlockPos pos=entry.getKey();
            Target state=entry.getValue();
            if(!inRange(client,pos,options.range()) || portalOrUnknownAround(world,pos)) {
                state.clearTicks=0;
                continue;
            }
            if(state.clearTicks<2) state.clearTicks++;
            if(state.clearTicks<2 || options.enchanted() && state.tapped) continue;
            if(hit!=null && !pos.equals(mining)) continue;
            var check=world.clip(new ClipContext(client.player.getEyePosition(),Vec3.atCenterOf(pos),
                ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,client.player));
            if(check.getType()==HitResult.Type.BLOCK && check.getBlockPos().equals(pos)) hit=check;
        }
        if(hit==null) {
            stopMining(client);
            return;
        }
        int slot=findPickaxe(client,feature);
        if(slot<0) {
            stopMining(client);
            return;
        }
        if(client.player.getInventory().getSelectedSlot()!=slot) {
            stopMining(client);
            client.player.getInventory().setSelectedSlot(slot);
            // The next vanilla game-mode tick synchronizes the held slot before the break.
            return;
        }
        BlockPos target=hit.getBlockPos();
        boolean continuing=target.equals(mining) && slot==miningSlot && !options.enchanted();
        if(!continuing) {
            stopMining(client);
            boolean started=client.gameMode.startDestroyBlock(target,hit.getDirection());
            if(options.enchanted()) selected.get(target).tapped=true;
            if(started) {
                mining=target;
                miningSlot=slot;
                swing(client);
            }
        } else if(client.gameMode.continueDestroyBlock(target,hit.getDirection())) {
            swing(client);
        }
    }

    private static void swing(Minecraft client) {
        client.player.swing(InteractionHand.MAIN_HAND);
    }

    private static void syncContext(Minecraft client,Plugins.PortalFeature feature) {
        String id=feature==null?null:feature.id();
        if(client.level==world && java.util.Objects.equals(enabledId,id)) return;
        if(client.level==world) stopMining(client);
        else { mining=null;miningSlot=-1; }
        world=client.level;
        enabledId=id;
        brush=null;
        selected.clear();
    }

    private static void stopMining(Minecraft client) {
        if(mining!=null && client.gameMode!=null && client.level==world) client.gameMode.stopDestroyBlock();
        mining=null;
        miningSlot=-1;
    }

    private static boolean inRange(Minecraft client,BlockPos pos,int rangeTenths) {
        double range=rangeTenths/10.0;
        return client.player.distanceToSqr(Vec3.atCenterOf(pos))<=range*range
            && client.player.isWithinBlockInteractionRange(pos,0);
    }

    private static boolean loaded(ClientLevel level,BlockPos pos) {
        return level.hasChunk(pos.getX()>>4,pos.getZ()>>4);
    }

    private static boolean obsidian(ClientLevel level,BlockPos pos) {
        return level.getBlockState(pos).is(Blocks.OBSIDIAN);
    }

    private static boolean portalOrUnknownAround(ClientLevel level,BlockPos target) {
        for(BlockPos check:BlockPos.betweenClosed(target.offset(-1,-1,-1),target.offset(1,1,1))) {
            if(!loaded(level,check) || level.getBlockState(check).is(Blocks.NETHER_PORTAL)) return true;
        }
        return false;
    }

    private static int findPickaxe(Minecraft client,Plugins.PortalFeature feature) {
        for(int slot=0;slot<9;slot++) {
            ItemStack stack=client.player.getInventory().getItem(slot);
            if(!stack.is(ItemTags.PICKAXES)) continue;
            if(!feature.options().enchanted() || hasEnchantment(stack,feature.rule().enchantmentName())) return slot;
        }
        return -1;
    }

    private static boolean hasEnchantment(ItemStack stack,String name) {
        var enchantments=stack.get(DataComponents.ENCHANTMENTS);
        if(enchantments!=null) for(var enchantment:enchantments.keySet()) {
            if(matches(enchantment.value().description().getString(),name)) return true;
        }
        var lore=stack.get(DataComponents.LORE);
        if(lore!=null) for(var line:lore.lines()) {
            if(matches(line.getString(),name)) return true;
        }
        return false;
    }

    private static boolean matches(String displayed,String name) {
        String normalized=displayed.strip().replaceAll("\\s*[·・]\\s*","·");
        int start=normalized.indexOf(name);
        if(start<0) return false;
        int end=start+name.length();
        return (start==0 || !Character.isLetterOrDigit(normalized.codePointBefore(start))) &&
            (end==normalized.length() || !Character.isLetterOrDigit(normalized.codePointAt(end)));
    }
}
