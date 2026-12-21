package dev.momohub.store.runtime;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Display;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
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
        wait=50;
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
        double best=player.position().distanceTo(center)-0.25;
        Vec3 eye=player.getEyePosition();
        double entityReach=player.entityInteractionRange();
        Entity target=null;
        for(Entity e:client.level.entitiesForRendering()) {
            if(visited.contains(e.getId()) || e.isVehicle() || !e.isAlive()
                || !cushion(e)
                || e.getBoundingBox().distanceToSqr(eye)>entityReach*entityReach
                || client.level.clip(new ClipContext(eye,e.getBoundingBox().getCenter(),ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE,player)).getType()!=HitResult.Type.MISS) continue;
            double dist=e.position().distanceTo(center);
            if(dist<best) { target=e; best=dist; }
        }
        var inventory=player.getInventory();
        int selected=inventory.getSelectedSlot();
        int empty=selected;
        if(!inventory.getItem(empty).isEmpty()) {
            empty=0;
            while(empty<9 && !inventory.getItem(empty).isEmpty()) empty++;
        }
        InteractionHand hand=empty<9?InteractionHand.MAIN_HAND:
            player.getOffhandItem().isEmpty()?InteractionHand.OFF_HAND:null;
        BlockHitResult carpetHit=null;
        if(hand!=null) {
            int r=(int)Math.ceil(Math.min(64,reach))+1;
            var p=player.blockPosition();
            // Real carpet blocks are on the aisle floor. Compare them with nearby seat entities.
            for(var candidate:BlockPos.betweenClosed(p.offset(-r,-2,-r),p.offset(r,2,r))) {
                if(!client.level.getBlockState(candidate).is(BlockTags.WOOL_CARPETS) || used.contains(candidate)
                    || new AABB(candidate).distanceToSqr(eye)>reach*reach) continue;
                var seat=Vec3.atBottomCenterOf(candidate).add(0,.04,0);
                double dist=seat.distanceTo(center);
                if(dist>=best) continue;
                var hit=client.level.clip(new ClipContext(eye,seat,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,player));
                if(hit.getType()!=HitResult.Type.BLOCK || !hit.getBlockPos().equals(candidate)
                    || eye.distanceToSqr(hit.getLocation())>reach*reach) continue;
                mat=candidate.immutable();
                carpetHit=hit;
                best=dist;
            }
        }
        if(carpetHit!=null) {
            used.add(mat);
            start=player.position();
            wait=35;
            // Prefer main-hand use for servers that ignore offhand events.
            try {
                if(empty<9) inventory.setSelectedSlot(empty);
                client.gameMode.useItemOn(player,hand,carpetHit);
            } finally {
                inventory.setSelectedSlot(selected);
            }
            return true;
        }
        if(target==null) return false;
        visited.add(target.getId());
        pending=target;
        wait=30;
        var interaction=client.gameMode;
        interaction.interact(player, target, new EntityHitResult(target), InteractionHand.MAIN_HAND);
        return true;
    }
}
