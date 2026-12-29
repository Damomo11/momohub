package dev.momohub.store.runtime;

import dev.momohub.platform.ScreenCompat;
import dev.momohub.platform.InventoryCompat;
import static dev.momohub.Automation.Task.BUILDER;

import dev.momohub.Preferences;
import dev.momohub.store.AislePlan;
import static dev.momohub.Texts.t;
import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;

/** Measure direct air placement. No predicted blocks, support clicks or block breaking. */
final class BarrelBuilder {
    private static BarrelBuilder active;
    private final Minecraft client;
    private final net.minecraft.client.player.LocalPlayer owner;
    private final Preferences prefs;
    private final ClientLevel level;
    private final Vec3 eye,feet;
    private final BlockPos origin;
    private final Direction forward, right;
    private final int previous;
    private int swapped=-1;
    private final double horizontal,vertical,depth;
    private double range,confirmed;
    private List<BlockPos> barrels;
    private BlockPos pending;
    private int wait,placed,cooldown;
    private boolean probing=true;

    static double reach(Minecraft client,Preferences prefs) {
        return prefs.store.autoReach?client.player.blockInteractionRange():prefs.store.reach;
    }
    static void configure(Preferences prefs) {
        var client=Minecraft.getInstance();
        prefs.storeReach=()->client.player==null?t("store.join_for_reach","进入世界后读取"):
            t("store.blocks_value","%s 格",decimal(client.player.blockInteractionRange()));
        prefs.storePlan=()->{
            if(client.player==null || client.level==null) return t("store.join_for_plan","进入世界后计算");
            var demo=new BarrelBuilder(client,prefs);
            return t("store.barrels_estimate","最多 %s 个木桶",demo.barrels.size());
        };
        prefs.buildStore=()->{
            if(client.level==null || client.player==null || client.gameMode==null || active!=null
                || prefs.active("soul") || client.player.isSpectator() || client.player.isPassenger()
                || client.player.containerMenu!=client.player.inventoryMenu) {
                ScreenCompat.overlay(client,Component.literal(t("common.return_to_player_view","请先回到玩家视角")),false);
                return;
            }
            if(!client.player.isAlive() || !client.player.inventoryMenu.getCarried().isEmpty()
                || !prefs.automation.acquire(BUILDER)) {
                ScreenCompat.overlay(client,Component.literal(t("common.finish_other_task","请先结束其他操作")),false);
                return;
            }
            active=new BarrelBuilder(client,prefs);
            ScreenCompat.set(client,null);
        };
        ClientTickEvents.END_CLIENT_TICK.register(mc->{
            if(active!=null) active.step();
        });
    }
    private BarrelBuilder(Minecraft client,Preferences prefs) {
        this.prefs=prefs;
        owner=client.player;
        this.client=client;
        level=client.level;
        eye=client.player.getEyePosition(); feet=client.player.position();
        origin=BlockPos.containing(feet);
        forward=owner.getDirection();
        right=forward.getClockWise();
        previous=client.player.getInventory().getSelectedSlot();
        horizontal=offsetInCell(right);
        vertical=eye.y-origin.getY();
        depth=offsetInCell(forward);
        range=prefs.store.probeLimit;
        plan();
    }
    private double offsetInCell(Direction direction) {
        int x=direction.getStepX(), z=direction.getStepZ();
        return .5+x*(eye.x-origin.getX()-.5)+z*(eye.z-origin.getZ()-.5);
    }
    private void plan() {
        barrels=AislePlan.build(range,horizontal,vertical,depth).stream()
            .map(c->origin.relative(forward,c.forward()).relative(right,c.across()).above(c.up())).toList();
    }
    private static String decimal(double value) { return String.format(Locale.ROOT,"%.2f",value); }
    private Vec3 contact(BlockPos p) {
        return new Vec3(Math.clamp(eye.x,p.getX()+.001,p.getX()+.999),
            Math.clamp(eye.y,p.getY()+.001,p.getY()+.999),Math.clamp(eye.z,p.getZ()+.001,p.getZ()+.999));
    }
    private int available() {
        if(client.player.getAbilities().instabuild) return Integer.MAX_VALUE;
        int count=0;
        for(int i=0;i<36;i++) {
            var s=client.player.getInventory().getItem(i);
            if(s.is(Items.BARREL)) count+=s.getCount();
        }
        return count;
    }
    private void select(int slot) {
        var inv=client.player.getInventory();
        if(inv.getSelectedSlot()==slot) return;
        inv.setSelectedSlot(slot);
        client.player.connection.send(new ServerboundSetCarriedItemPacket(slot));
    }
    private void swap(int slot) {
        var menu=client.player.inventoryMenu;
        InventoryCompat.swap(client.gameMode,menu.containerId,slot,previous,client.player);
    }
    private void restore() {
        if(swapped>=0 && client.player.containerMenu==client.player.inventoryMenu) {
            swap(swapped);
            swapped=-1;
        }
    }
    private boolean equip() {
        var inv=client.player.getInventory();
        if(inv.getSelectedItem().is(Items.BARREL)) return true;
        restore();
        for(int i=0;i<36;i++) if(inv.getItem(i).is(Items.BARREL)) {
            if(i<9) select(i);
            else {
                int slot=client.player.inventoryMenu.findSlot(inv,i).orElse(-1);
                if(slot<0) return false;
                select(previous); swapped=slot; swap(slot);
            }
            return inv.getSelectedItem().is(Items.BARREL);
        }
        return false;
    }
    private void message(String text) {
        ScreenCompat.overlay(client,Component.literal(t("store.build_status","仓库建造 · %s",text)),false);
    }
    private void end(String reason) {
        active=null;
        boolean owned=prefs.automation.owns(BUILDER);
        prefs.automation.release(BUILDER);
        if(owned && owner==client.player && owner.isAlive() && client.level==level && client.gameMode!=null) {
            restore(); select(previous);
            message(reason);
            var message=Component.literal(t("store.build_status","仓库建造 · %s",reason));
            client.player.sendSystemMessage(message);
        }
    }
    private void step() {
        var player=client.player;
        if(player!=owner || !prefs.automation.owns(BUILDER) || prefs.active("soul") || client.level!=level || client.gameMode==null || !player.isAlive()
            || ScreenCompat.current(client)!=null || player.isPassenger() || player.containerMenu!=player.inventoryMenu
            || !player.inventoryMenu.getCarried().isEmpty() || player.position().distanceToSqr(feet)>.04) {
            end(t("store.build_stopped","已停止 · 新放置 %s 个",placed)); return;
        }
        if(cooldown>0) { cooldown--; return; }
        if(pending!=null) {
            if(level.getBlockState(pending).is(Blocks.BARREL)) {
                placed++;
                confirmed=Math.max(confirmed,contact(pending).distanceTo(eye));
                probing=false;
                pending=null;
                cooldown=1;
                return;
            }
            if(--wait>0) return;
            if(!probing) { end(t("store.build_unconfirmed","放置未确认 · 已放 %s 个，请检查范围或权限",placed)); return; }
            if(!level.getBlockState(pending).isAir()) { end(t("store.probe_obstructed","试放位置被占用")); return; }
            if((range-=.5)<2) { end(t("store.no_air_placement","未确认凭空放置，无法测定距离")); return; }
            pending=null;
            plan();
        }
        int length=barrels.size()/AislePlan.BARRELS_PER_SECTION;
        if(length==0) { end(t("store.build_too_short","交互距离不足，无法建造通道")); return; }
        for(int z=0;z<length;z++) {
            BlockPos bottom=origin.relative(forward,z), top=bottom.above();
            if(!level.hasChunkAt(bottom) || !level.isInWorldBounds(top)) {
                end(t("store.build_unloaded","仓库超出已加载区域")); return;
            }
            var floorShape=level.getBlockState(bottom).getCollisionShape(level,bottom);
            if((!floorShape.isEmpty() && floorShape.max(Direction.Axis.Y)>1.0/16) ||
                !level.getBlockState(top).getCollisionShape(level,top).isEmpty()) {
                end(t("store.aisle_obstructed","通道被占用 · %s",bottom.toShortString())); return;
            }
        }
        int count=0;
        BlockPos next=null;
        double farthest=-1;
        for(var p:barrels) {
            if(!level.isInWorldBounds(p) || !level.hasChunkAt(p)) { end(t("store.build_unloaded","仓库超出已加载区域")); return; }
            var state=level.getBlockState(p);
            if(state.is(Blocks.BARREL)) continue;
            if(!state.isAir()) { end(t("store.build_obstructed","放置位置被占用 · %s",p.toShortString())); return; }
            count++;
            double distance=contact(p).distanceToSqr(eye);
            if(next==null || probing && distance>farthest) { farthest=distance; next=p; }
        }
        if(next==null) {
            String done=t("store.build_complete","通道已完成 · %s 格长 · %s 个木桶",length,barrels.size());
            if(placed>0) done+=t("store.build_confirmed_distance"," · 最远确认 %s 格",decimal(confirmed));
            end(done); return;
        }
        if(!probing && available()<count) { end(t("store.build_needed","通道长 %s 格，还需 %s 个木桶",length,count)); return; }
        if(!equip()) { end(t("store.build_get_barrels","请准备木桶")); return; }
        pending=next;
        wait=probing?16:45;
        message(probing?t("store.build_probe","试放距离 %s 格",decimal(range)):
            t("store.build_progress","已放 %s · 剩余 %s",placed,count));
        var hit=new BlockHitResult(contact(next),Direction.UP,next,false);
        player.connection.send(new ServerboundUseItemOnPacket(InteractionHand.MAIN_HAND,hit,0));
    }
}
