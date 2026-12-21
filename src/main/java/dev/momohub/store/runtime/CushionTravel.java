package dev.momohub.store.runtime;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Display;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class CushionTravel {
    private final Set<Integer> visited=new HashSet<>();
    private Entity pending;
    private BlockPos mat;
    private Vec3 start;
    private final Set<BlockPos> used=new HashSet<>();
    private int wait;
    private boolean leaving;

    private static boolean cushion(Entity entity) {
        String path=BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath();
        if(path.equals("cushion") || path.endsWith("_cushion")) return true;
        if(entity instanceof Display.ItemDisplay display)
            return display.getSlot(0).get().is(ItemTags.WOOL_CARPETS);
        return entity instanceof Display.BlockDisplay display && display.blockRenderState()!=null
            && display.blockRenderState().blockState().is(BlockTags.WOOL_CARPETS);
    }

    void reset() { pending=null; mat=null; used.clear(); visited.clear(); leaving=false; wait=0; }
    boolean moving() { return pending!=null || mat!=null; }
    private void dismount(Minecraft client) {
        client.player.connection.send(new ServerboundPlayerInputPacket(new Input(false,false,false,false,false,true,false)));
        leaving=true;
        wait=24;
    }
    void cancel(Minecraft client) {
        if(pending!=null && client.player!=null && client.player.getVehicle()==pending) dismount(client);
        if(leaving && client.player!=null) client.player.connection.send(new ServerboundPlayerInputPacket(client.player.getLastSentInput()));
        reset();
    }
    boolean step(Minecraft client,BlockPos goal,double reach) {
        var player=client.player;
        if(mat!=null) {
            var vehicle=player.getVehicle();
            if(vehicle!=null && vehicle.position().distanceToSqr(Vec3.atCenterOf(mat))<4) {
                pending=vehicle;
                mat=null;
            } else if(player.position().distanceToSqr(start)>.25 || --wait<=0) {
                mat=null;
                return true;
            } else return true;
        }
        if(pending!=null) {
            if(leaving && player.getVehicle()!=pending) {
                player.connection.send(new ServerboundPlayerInputPacket(player.getLastSentInput()));
                pending=null;
                leaving=false;
                return true;
            }
            if(!leaving && player.getVehicle()!=null && (player.getVehicle()==pending ||
                player.getVehicle().position().distanceToSqr(pending.position())<2.25)) {
                pending=player.getVehicle();
                dismount(client);
            }
            if(--wait>0) return true;
            if(leaving) { cancel(client); return false; }
            pending=null;
            return true;
        }
        if(player.isPassenger() || visited.size()+used.size()>=128) return false;
        Vec3 center=Vec3.atCenterOf(goal);
        double best=player.position().distanceTo(center)-0.05;
        Entity target=null;
        for(Entity e:client.level.entitiesForRendering()) {
            if(visited.contains(e.getId()) || e.isVehicle() || !e.isAlive()
                || !cushion(e)
                || e.getBoundingBox().distanceToSqr(player.getEyePosition())>Math.pow(Math.max(5.2,player.entityInteractionRange()),2)) continue;
            double dist=e.position().distanceTo(center);
            if(dist<best) { target=e; best=dist; }
        }
        if(target==null) {
            int r=(int)Math.ceil(Math.min(8,reach))+1;
            var p=player.blockPosition();
            for(var candidate:BlockPos.betweenClosed(p.offset(-r,-r,-r),p.offset(r,r,r))) {
                if(!client.level.getBlockState(candidate).is(BlockTags.WOOL_CARPETS) || used.contains(candidate)
                    || new AABB(candidate).distanceToSqr(player.getEyePosition())>reach*reach) continue;
                var seat=Vec3.atBottomCenterOf(candidate);
                double dist=seat.distanceTo(center);
                if(dist<best) { mat=candidate.immutable(); best=dist; }
            }
            if(mat==null) return false;
            used.add(mat);
            start=player.position();
            wait=18;
            var hand=player.getMainHandItem().getItem() instanceof net.minecraft.world.item.BlockItem
                ?InteractionHand.OFF_HAND:InteractionHand.MAIN_HAND;
            if(player.getItemInHand(hand).getItem() instanceof net.minecraft.world.item.BlockItem) return false;
            client.gameMode.useItemOn(player,hand,new BlockHitResult(Vec3.atBottomCenterOf(mat).add(0,.0625,0),Direction.UP,mat,false));
            return true;
        }
        visited.add(target.getId());
        pending=target;
        wait=30;
        var interaction=client.gameMode;
        interaction.interact(player, target, new EntityHitResult(target), InteractionHand.MAIN_HAND);
        return true;
    }
}
