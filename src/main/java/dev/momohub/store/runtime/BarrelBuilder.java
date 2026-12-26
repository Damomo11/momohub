package dev.momohub.store.runtime;

import dev.momohub.platform.ScreenCompat;
import dev.momohub.platform.InventoryCompat;
import static dev.momohub.Automation.Task.BUILDER;

import dev.momohub.Preferences;
import dev.momohub.store.RingPlan;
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
    private final boolean alongX;
    private final int previous;
    private int swapped=-1;
    private final double horizontal,vertical;
    private double range,confirmed;
    private List<BlockPos> ring;
    private BlockPos pending;
    private int wait,placed,cooldown;
    private boolean probing=true;

    static double reach(Minecraft client,Preferences prefs) {
        return prefs.store.autoReach?client.player.blockInteractionRange():prefs.store.reach;
    }
    static void configure(Preferences prefs) {
        var client=Minecraft.getInstance();
        prefs.storeReach=()->client.player==null?"进入世界后读取":
            String.format(Locale.ROOT,"%.2f 格",client.player.blockInteractionRange());
        prefs.storePlan=()->{
            if(client.player==null || client.level==null) return "进入世界后计算";
            var demo=new BarrelBuilder(client,prefs);
            return "最多约 "+demo.ring.size()+" 个木桶";
        };
        prefs.buildStore=()->{
            if(client.level==null || client.player==null || client.gameMode==null || active!=null
                || prefs.active("soul") || client.player.isSpectator() || client.player.isPassenger()
                || client.player.containerMenu!=client.player.inventoryMenu) {
                ScreenCompat.overlay(client,Component.literal("请先回到玩家视角"),false);
                return;
            }
            if(!client.player.isAlive() || !client.player.inventoryMenu.getCarried().isEmpty()
                || !prefs.automation.acquire(BUILDER)) {
                ScreenCompat.overlay(client,Component.literal("请先结束其他操作"),false);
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
        origin=BlockPos.containing(eye);
        alongX=(Math.round(client.player.getYRot()/90f)&1)==0;
        previous=client.player.getInventory().getSelectedSlot();
        horizontal=alongX?eye.x-origin.getX():eye.z-origin.getZ();
        vertical=eye.y-origin.getY();
        range=prefs.store.probeLimit;
        plan();
    }
    private void plan() {
        ring=RingPlan.ring(range,horizontal,vertical).stream().map(c->
            origin.offset(alongX?c.u():0,c.v(),alongX?0:c.u())).toList();
    }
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
        ScreenCompat.overlay(client,Component.literal("木桶试放 · "+text),false);
    }
    private void end(String reason) {
        active=null;
        boolean owned=prefs.automation.owns(BUILDER);
        prefs.automation.release(BUILDER);
        if(owned && owner==client.player && owner.isAlive() && client.level==level && client.gameMode!=null) {
            restore(); select(previous);
            message(reason);
            var message=Component.literal("木桶试放 · "+reason);
            client.player.sendSystemMessage(message);
        }
    }
    private void step() {
        var player=client.player;
        if(player!=owner || !prefs.automation.owns(BUILDER) || prefs.active("soul") || client.level!=level || client.gameMode==null || !player.isAlive()
            || ScreenCompat.current(client)!=null || player.isPassenger() || player.containerMenu!=player.inventoryMenu
            || !player.inventoryMenu.getCarried().isEmpty() || player.position().distanceToSqr(feet)>.04) {
            end("已停止 · 新放置 "+placed+" 个"); return;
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
            if(!probing) { end("放置未确认 · 已放 "+placed+" 个，请检查范围或权限"); return; }
            if(!level.getBlockState(pending).isAir()) { end("试放位置被占用"); return; }
            if((range-=.5)<2) { end("未确认凭空放置，无法测定距离"); return; }
            pending=null;
            plan();
        }
        int count=0;
        BlockPos next=null;
        double farthest=-1;
        for(var p:ring) {
            if(!level.isInWorldBounds(p) || !level.hasChunkAt(p)) { end("圆环超出已加载区域"); return; }
            var state=level.getBlockState(p);
            if(state.is(Blocks.BARREL)) continue;
            if(!state.isAir()) { end("外圈被占用 · "+p.toShortString()); return; }
            count++;
            double distance=contact(p).distanceToSqr(eye);
            if(next==null || probing && distance>farthest) { farthest=distance; next=p; }
        }
        var across=ring.stream().mapToInt(p->alongX?p.getX():p.getZ()).summaryStatistics();
        int width=across.getMax()-across.getMin()+1;
        if(next==null) {
            end("已闭合 · "+width+" × "+(ring.stream().mapToInt(BlockPos::getY).max().orElseThrow()-
                ring.stream().mapToInt(BlockPos::getY).min().orElseThrow()+1)+" 格 · "+ring.size()+" 桶"+
                (placed>0?String.format(Locale.ROOT," · 最远确认 %.2f 格",confirmed):"")); return;
        }
        if(!probing && available()<count) { end("已测得外圈 · "+width+" 格宽，还需 "+count+" 个木桶"); return; }
        if(!equip()) { end("请准备木桶"); return; }
        pending=next;
        wait=probing?16:45;
        message(probing?String.format(Locale.ROOT,"向内试放 %.1f 格",range):"已放 "+placed+" · 剩余 "+count);
        var hit=new BlockHitResult(contact(next),Direction.UP,next,false);
        player.connection.send(new ServerboundUseItemOnPacket(InteractionHand.MAIN_HAND,hit,0));
    }
}
