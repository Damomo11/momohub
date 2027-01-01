package dev.momohub.store.runtime;

import static dev.momohub.Texts.t;

import dev.momohub.platform.ScreenCompat;
import dev.momohub.Preferences;
import dev.momohub.platform.ContainerGuard;
import static dev.momohub.Automation.Task.STORE;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import java.nio.file.Path;
import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.*;

public final class StoreClient {
    private static Preferences prefs;
    private static Path directory;
    private static StoreClient live;
    private static int requested;
    private final Minecraft client;
    private final ClientLevel level;
    private final StoreCache cache;
    private boolean ready,broken,internal,closing,received;
    private StoreScreen view;
    final StoreScreen.Catalog catalog=new StoreScreen.Catalog();
    private long warehouse;
    private final CushionTravel travel=new CushionTravel();
    private final StoreWalk walk=new StoreWalk();
    private final Deque<BlockPos> targets=new ArrayDeque<>(),fallback=new ArrayDeque<>();
    private final Map<BlockPos,Integer> sent=new LinkedHashMap<>();
    private int tick,timeout,total,missed;
    private StoreCache.Scan scan;
    private StoreRoute route;
    private boolean remote,handshake;
    private BlockPos current;
    private Iterator<BlockPos> looseTargets=Collections.emptyIterator();
    private boolean awaitingBarrel;
    private Component expectedName;
    private final net.minecraft.client.player.LocalPlayer owner;
    private AbstractContainerMenu opened;
    private BoxTransfer loan;
    private boolean openBoxInBarrelView=true;
    private boolean unpacking,allowUnpack,cancelling;
    private final Deque<Map.Entry<Stock,Integer>> batch=new ArrayDeque<>();
    private int batchTotal,batchDone;
    private Stock key;
    private boolean deposit,confirm,whole,saveBoxes;
    private int wanted,moved,before,planned,boxedUnits;
    private String note="";

    public static void configure(Preferences settings,Path dir) {
        prefs=settings;
        directory=dir;
        prefs.syncStore=()->sync(prefs.store.radius);
        BarrelBuilder.configure(settings);
        StoreServux.init();
        ClientTickEvents.END_CLIENT_TICK.register(StoreClient::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler,mc)->{ requested=0; detach(); });
        ClientLifecycleEvents.CLIENT_STOPPING.register(mc->{ detach(); StoreCache.flush(); });
        UseBlockCallback.EVENT.register((player,world,hand,hit)->{
            var s=live;
            if(s==null || world!=s.level || player!=s.client.player || s.internal || !prefs.active("store")
                || prefs.active("soul") || player.isSpectator() || !world.getBlockState(hit.getBlockPos()).is(Blocks.BARREL))
                return InteractionResult.PASS;
            var barrel=s.cache.barrels.get(hit.getBlockPos());
            if(barrel==null) return InteractionResult.PASS;
            if(ScreenCompat.current(s.client)==null && player.containerMenu==player.inventoryMenu && !s.busy()) {
                s.warehouse=barrel.warehouse();
                s.note="";
                s.show();
            }
            return InteractionResult.FAIL;
        });
    }
    private static void detach() {
        StoreServux.stop();
        prefs.automation.release(STORE);
        if(live!=null) { live.cache.save(); live.savePreferences(); }
        live=null;
    }
    public static Vec2 walkInput() {
        var store=live;
        if(store==null || !store.walk.moving() || !prefs.automation.owns(STORE)
            || store.client.player!=store.owner || !prefs.active("store") || prefs.active("soul")
            || ScreenCompat.current(store.client)!=store.view || store.client.level!=store.level) return null;
        var player=store.client.player;
        return player!=null && player.isAlive() && !player.isSpectator() && player.containerMenu==player.inventoryMenu
            ?store.walk.input(player):null;
    }
    public static boolean walkJump() {
        return live!=null && live.walk.jump(live.owner);
    }
    private StoreClient(Minecraft mc) {
        client=mc;
        level=mc.level;
        owner=mc.player;
        var local=mc.getSingleplayerServer();
        var server=mc.getCurrentServer();
        String host=local!=null?"local:"+local.getWorldPath(LevelResource.ROOT).normalize().toAbsolutePath():
            server!=null?server.ip.toLowerCase(Locale.ROOT):mc.getConnection().getConnection().getRemoteAddress().toString();
        cache=new StoreCache(directory,host+"\n"+mc.player.getUUID()+"\n"+level.dimension().identifier(),level.registryAccess());
    }

    public static int sync(int radius) {
        var client=Minecraft.getInstance();
        if(client.player==null || client.level==null || client.gameMode==null || client.player.isSpectator() || prefs.active("soul")) {
            ScreenCompat.overlay(client,Component.literal(t("common.return_to_player_view","请先回到玩家视角")),false);
            return 0;
        }
        if(live!=null && live.busy()) return 0;
        if(!prefs.active("store")) { prefs.toggle("store"); prefs.save(); }
        requested=Math.clamp(radius,1,128);
        return 1;
    }
    private static void tick(Minecraft client) {
        if(live!=null && (client.level!=live.level || client.player!=live.owner)) { requested=0; detach(); }
        if(client.level==null || client.player==null || client.gameMode==null) return;
        if(!prefs.active("store")) {
            requested=0;
            if(live!=null && live.busy()) live.finish(t("ui.stopped","操作已停止"));
            if(live!=null && ScreenCompat.current(client)==live.view && live.view!=null) ScreenCompat.set(client,null);
            return;
        }
        if(live==null) live=new StoreClient(client);
        live.advance();
    }
    private void advance() {
        tick++;
        if(!ready && !broken && cache.loading.isDone()) {
            try {
                var loaded=cache.loading.join();
                cache.barrels.putAll(loaded);
                loaded.clear();
                ready=true;
        if(cache.unavailable()>0) message(t("store.unknown_slots","%s 格物品暂不可识别，已保留原数据",cache.unavailable()));
            }
            catch(RuntimeException ex) { broken=true; message(t("ui.could_not_read_the_cache_the_file_was_kept_see_the_log","缓存读取失败，已保留原文件，请查看日志")); }
        }
        if(broken) {
            if(requested>0) message(t("ui.could_not_read_the_cache_the_file_was_kept_see_the_log","缓存读取失败，已保留原文件，请查看日志"));
            requested=0;
            return;
        }
        if(!ready) return;
        if(cache.hadError()) message(t("ui.could_not_read_or_write_the_barrel_cache","木桶缓存读写失败，请检查本地文件"));
        if(requested>0) {
            int radius=requested;
            requested=0;
            if(!prefs.automation.available(STORE)) message(t("ui.another_task_is_handling_items","其他自动化任务正在操作物品"));
            else if(client.player.containerMenu==client.player.inventoryMenu && client.player.isAlive() && prefs.automation.acquire(STORE)) scan(radius);
            else message(t("ui.close_the_container_first","请先关闭容器"));
        }
        if(!busy()) {
            if(ScreenCompat.current(client)!=view) view=null;
            return;
        }
        if(!prefs.automation.owns(STORE) || ScreenCompat.current(client)!=view || !client.player.isAlive() || client.player.isSpectator() || prefs.active("soul")) {
            finish(t("ui.stopped_2","已停止"));
            return;
        }
        if(remote) { pump(); return; }
        if(current==null) {
            current=looseTargets.hasNext()?looseTargets.next():targets.poll();
            if(current==null) {
                if(!unpacking && allowUnpack && moved<wanted) {
                    unpacking=true;
                    queuePickup(index().positions(key,false));
                    if(!targets.isEmpty()) return;
                }
                complete(); return;
            }
            travel.reset();
        }
        if(loan!=null && loan.phase==BoxTransfer.Phase.OPEN) {
            if(++loan.wait<3) return;
            if(cancelling) { returnBox(""); return; }
            var menu=opened==null?client.player.inventoryMenu:opened;
            opened=null;
            received=false;
            timeout=tick+50;
            if(!loan.open(client,menu)) {
                opened=menu==client.player.inventoryMenu?null:menu;
                returnBox(t("ui.box_withdrawal_unconfirmed_check_your_inventory","取盒未确认，请检查背包"));
            }
            return;
        }
        if(opened!=null) {
            if(client.player.containerMenu!=opened) { finish(t("ui.the_barrel_closed_try_again","木桶已关闭，请重试")); return; }
            if(received) handleMenu();
            else if(tick>=timeout) {
                if(loan!=null && loan.phase==BoxTransfer.Phase.EXTRACT) returnBox(t("ui.no_shulker_box_contents_received","未收到盒内数据"));
                else finish(t("ui.no_barrel_contents_received","未收到木桶数据"));
            }
            return;
        }
        if(timeout!=0) {
            if(tick>=timeout) {
                if(loan!=null && loan.phase==BoxTransfer.Phase.WAIT) {
                    boolean sameWindow=loan.clickMenu!=client.player.inventoryMenu;
                    boolean restored=restoreBoxClick();
                    if(sameWindow && restored && !cancelling) {
                        openBoxInBarrelView=false;
                        loan.wait=0;
                        loan.phase=BoxTransfer.Phase.OPEN;
                    } else returnBox(restored?t("ui.the_server_does_not_support_quick_shulker_access","服务器未开启快捷潜影盒"):t("ui.box_opening_unconfirmed_check_your_items","开盒未确认，请检查物品"));
                } else if(confirm || loan!=null) finish(t("ui.transfer_unconfirmed_resync_storage","未确认本次存取，请重新同步"));
                else finish(t("ui.timed_out_waiting_for_the_barrel","等待木桶超时，已停止以免错认延迟打开的容器"));
            }
            return;
        }
        if(client.player.containerMenu!=client.player.inventoryMenu || !client.player.inventoryMenu.getCarried().isEmpty()) {
            finish(t("ui.close_the_other_container_first","请先关闭其他容器"));
            return;
        }
        if(!level.hasChunkAt(current) || !level.getBlockState(current).is(Blocks.BARREL)) {
            if(scan==null && level.hasChunkAt(current)) cache.remove(current);
            skip(); return;
        }
        double reach=BarrelBuilder.reach(client,prefs);
        var hit=StoreWalk.barrelHit(owner,owner.getEyePosition(),current,reach,route);
        if(travel.moving() || hit==null) {
            var station=route.station(current,owner.blockPosition().getY());
            if(prefs.store.cushion && !walk.moving() && (travel.moving() || !StoreWalk.atStation(station,owner.blockPosition()))
                && travel.step(client,station==null?current:station,reach)) return;
            if(!walk.step(client,current,reach,route)) skip();
            return;
        }
        walk.stop();
        // A delayed verification must not leave a completed transfer out of the disk snapshot.
        timeout=tick+(confirm || loan!=null?120:50);
        var entity=level.getBlockEntity(current);
        if(!(entity instanceof BarrelBlockEntity barrel)) { skip(); return; }
        expectedName=barrel.getCustomName();
        awaitingBarrel=true;
        internal=true;
        try {
            client.gameMode.useItemOn(client.player,InteractionHand.MAIN_HAND,hit);
        } finally { internal=false; }
    }

    private void message(String text) {
        ScreenCompat.overlay(client,Component.literal(t("store.status","木桶仓库 · %s",text)),false);
    }
    private void show() {
        view=new StoreScreen(this,prefs.scale);
        ScreenCompat.set(client,view);
    }
    private void scan(int radius) {
        var origin=client.player.blockPosition();
        var found=new ArrayList<BlockPos>();
        int r2=radius*radius;
        for(int x=(origin.getX()-radius)>>4;x<=(origin.getX()+radius)>>4;x++)
            for(int z=(origin.getZ()-radius)>>4;z<=(origin.getZ()+radius)>>4;z++) {
                var chunk=level.getChunkSource().getChunk(x,z,ChunkStatus.FULL,false);
                if(chunk==null) continue;
                for(var p:chunk.getBlockEntitiesPos()) {
                    if(p.distSqr(origin)<=r2 && chunk.getBlockState(p).is(Blocks.BARREL)) found.add(p.immutable());
                }
            }
        if(!cache.barrels.isEmpty()) warehouse=cache.barrels.values().iterator().next().warehouse();
        else warehouse=origin.asLong();
        scan=cache.new Scan(warehouse);
        route=new StoreRoute(found,origin,owner.getDirection(),prefs.store.aisleAxis);
        targets.addAll(found);
        total=targets.size(); missed=0;
        note="";
        show();
        if(total==0) { complete(); return; }
        remote=prefs.store.servux && StoreServux.start();
        if(!remote) route.order(targets,origin);
        handshake=remote;
        timeout=remote?tick+65:0;
    }
    private void pump() {
        if(handshake && tick<timeout) return;
        if(handshake) {
            if(StoreServux.nextChannel()) timeout=tick+65;
            else fallbackToLocal();
            return;
        }
        for(var it=sent.entrySet().iterator();it.hasNext();) {
            var request=it.next();
            if(request.getValue()>tick) break;
            fallback.add(request.getKey());
            it.remove();
        }
        for(int i=0;i<12 && sent.size()<96 && !targets.isEmpty();i++) {
            BlockPos pos=targets.remove();
            sent.put(pos,tick+80);
            if(!StoreServux.request(pos)) { fallbackToLocal(); return; }
        }
        if(targets.isEmpty() && sent.isEmpty()) {
            if(!fallback.isEmpty() && StoreServux.nextChannel()) {
                targets.addAll(fallback); fallback.clear();
                handshake=true; timeout=tick+65;
            } else fallbackToLocal();
        }
    }
    private void fallbackToLocal() {
        stopRemote();
        route.order(targets,owner.blockPosition());
    }
    private void stopRemote() {
        StoreServux.stop();
        targets.addAll(sent.keySet());
        targets.addAll(fallback);
        sent.clear(); fallback.clear();
        timeout=0; remote=handshake=false;
    }
    static void reply(int kind,BlockPos pos,CompoundTag tag) {
        var s=live;
        if(s==null || !s.remote || s.level!=s.client.level) return;
        if(kind==1) { s.handshake=false; return; }
        if(kind!=5 || pos==null || s.sent.remove(pos)==null) return;
        try {
            if(tag==null || !tag.getStringOr("id","minecraft:barrel").equals("minecraft:barrel")
                || !s.level.getBlockState(pos).is(Blocks.BARREL)) throw new IllegalArgumentException();
            s.scan.record(pos,StoreCache.items(s.level.registryAccess(),tag));
        } catch(RuntimeException badData) { s.fallback.add(pos); }
    }

    public static boolean hide(Screen screen) {
        var s=live;
        if(s==null) return false;
        if(screen==null && ScreenCompat.current(s.client)==s.view) {
            if(s.closing) return true;
            // Some servers explicitly close the old barrel screen before opening the box.
            if(s.loan!=null && s.loan.phase==BoxTransfer.Phase.WAIT && s.client.player!=null
                && s.loan.clickMenu!=s.client.player.inventoryMenu
                && s.client.player.containerMenu==s.client.player.inventoryMenu) return true;
        }
        if(!s.busy() || !prefs.automation.owns(STORE) || s.current==null || s.timeout==0
            || s.opened!=null || ScreenCompat.current(s.client)!=s.view || s.client.level!=s.level || s.client.player!=s.owner
            || !s.level.getBlockState(s.current).is(Blocks.BARREL)
            || !(screen instanceof AbstractContainerScreen<?> container)) return false;
        var menu=container.getMenu();
        if(menu!=s.owner.containerMenu || !ContainerGuard.layout(menu,s.owner.getInventory())) return false;
        if(s.loan!=null && s.loan.phase==BoxTransfer.Phase.WAIT) {
            s.loan.phase=BoxTransfer.Phase.EXTRACT;
        } else {
            if(!s.awaitingBarrel || !(screen instanceof ContainerScreen)
                || !ContainerGuard.barrelTitle(screen.getTitle(),s.expectedName)) return false;
            s.awaitingBarrel=false;
        }
        s.opened=menu;
        return true;
    }
    public static void received(int id,int slots) {
        var s=live;
        if(s!=null && s.opened!=null && s.opened.containerId==id && slots==63) s.received=true;
    }
    private void closeMenu() {
        if(opened!=null && client.player!=null && client.player.containerMenu==opened) {
            closing=true;
            try { client.player.closeContainer(); }
            finally { closing=false; }
        }
        opened=null; received=false; timeout=0; awaitingBarrel=false; expectedName=null;
    }

    private void handleMenu() {
        if(!opened.getCarried().isEmpty() || !level.getBlockState(current).is(Blocks.BARREL)) {
            finish(t("ui.the_container_changed","容器状态已改变")); return;
        }
        var stacks=Stock.read(opened);
        if(unpacking) { handleBox(stacks); return; }
        if(scan!=null) {
            scan.record(current,stacks);
            next();
            return;
        }
        int actual=whole?stacks.stream().filter(key::fullBox).mapToInt(ItemStack::getCount).sum()*key.perBox():key.count(stacks);
        if(confirm) {
            cache.update(current,warehouse,stacks);
            int delta=deposit?actual-before:before-actual;
            if(delta!=planned) { finish(t("ui.the_item_count_changed_check_your_stock","物品数量已变化，请核对库存")); return; }
            moved+=delta;
            if(moved>=wanted) complete();
            else if(whole && moved==boxedUnits) {
                next();
                targets.clear();
                whole=false;
                allowUnpack=quick();
                queueLoose(key,false);
            } else next();
            return;
        }
        if(planned==0) {
            before=actual;
            cache.update(current,warehouse,stacks);
        }
        int amount=0;
        if(whole) {
            // Match live contents again. Transfer the original box and verify its removal on reopen.
            if(client.player.getInventory().getFreeSlot()>=0) for(var stack:stacks) {
                if(!key.fullBox(stack)) continue;
                amount=new BarrelTransfer(client,opened,new Stock(stack),false).move(1)*key.perBox();
                if(amount>0) break;
            }
        } else {
            int max=Math.min(wanted-moved-planned,key.player(client.player.getInventory(),!deposit));
            amount=new BarrelTransfer(client,opened,key,deposit).move(max);
        }
        if(amount>0) {
            planned+=amount;
            if(moved+planned<(whole?boxedUnits:wanted)) return;
        }
        if(planned==0 && whole && client.player.getInventory().getFreeSlot()<0) finish(result()+" · "+t("ui.inventory_full","背包已满"));
        else if(planned==0) next();
        else {
            // Re-open to read server state instead of persisting local click predictions.
            closeMenu();
            confirm=true;
        }
    }
    private boolean containsPacked(List<ItemStack> stacks) {
        for(var s:stacks) if(Stock.box(s) && key.count(Stock.contents(s))>0) return true;
        return false;
    }
    private void returnBox(String reason) {
        closeMenu();
        loan.phase=BoxTransfer.Phase.RETURN;
        loan.error=reason;
    }
    private boolean restoreBoxClick() {
        boolean restored=loan.rollbackClick(client);
        if(client.player!=null && loan.clickMenu==client.player.containerMenu && loan.clickMenu!=client.player.inventoryMenu) {
            opened=loan.clickMenu;
            closeMenu();
        }
        return restored;
    }
    private void handleBox(List<ItemStack> stacks) {
        if(loan!=null && loan.phase==BoxTransfer.Phase.EXTRACT) {
            if(loan.extracted==0 && !ContainerGuard.matchesBox(loan.box,i->opened.getSlot(i).getItem())) {
                finish(t("ui.shulker_contents_changed_check_your_inventory","潜影盒内容不符，已停止，请检查背包"));
                return;
            }
            if(cancelling || loan.extract(client,opened)) returnBox(loan.error);
            return;
        }
        cache.update(current,warehouse,stacks);
        if(loan==null) {
            if(!containsPacked(stacks)) { next(); return; }
            loan=BoxTransfer.take(client,opened,key,wanted-moved);
        if(loan==null) { finish(result()+" · "+t("ui.leave_a_free_inventory_slot","拆盒需预留背包空位")); return; }
            if(!openBoxInBarrelView) closeMenu();
        } else if(loan.phase==BoxTransfer.Phase.RETURN) {
            if(!loan.putBack(client,opened)) { finish(t("ui.box_not_returned_check_your_inventory","盒子未放回，请检查背包")); return; }
            closeMenu();
        } else if(loan.phase==BoxTransfer.Phase.VERIFY) {
            if(!loan.verified(client,stacks)) { finish(t("ui.box_return_unconfirmed_check_the_barrel","回盒未确认，请检查木桶")); return; }
            moved+=loan.extracted;
            String reason=loan.error;
            loan=null;
            if(cancelling || !reason.isEmpty()) { finish(cancelling?t("ui.stopped_box_returned","已停止，盒子已放回"):reason); return; }
            if(moved>=wanted) complete();
            else if(!containsPacked(stacks)) next();
        }
    }
    private void complete() {
        if(scan!=null) scan.commit();
        if(batchTotal>0) {
            if(moved==wanted) batchDone++;
            if(!batch.isEmpty()) { next(); targets.clear(); startBatchItem(); return; }
            finish(t("store.deposited_batch","已存入 %s / %s 种物品",batchDone,batchTotal)); return;
        }
        finish(result());
    }
    private void skip() {
        if(confirm || loan!=null) { finish(t("ui.could_not_verify_transfer_resync_storage","无法复核存取，请重新同步")); return; }
        missed++;
        next();
    }
    private void next() {
        walk.stop();
        closeMenu();
        current=null; confirm=false; planned=0;
    }
    private String result() {
        if(scan!=null) return total==0?t("ui.no_barrels_in_range","范围内没有木桶"):
            t("store.synced","已同步 %s 个木桶",scan.index.size)+(missed==0?"":t("store.unread","，未读取 %s 个",missed));
        return (deposit?t("store.deposited","已存入 %s / %s",moved,wanted):t("store.withdrawn","已取出 %s / %s",moved,wanted))+
            (moved<wanted && missed>0?t("store.some_barrels_missed"," · 部分木桶未能打开"):"");
    }
    private void finish(String text) {
        if(loan!=null) {
            if(loan.phase==BoxTransfer.Phase.WAIT) restoreBoxClick();
            if(loan.phase!=BoxTransfer.Phase.VERIFY) message(t("ui.box_return_interrupted_check_your_inventory","回盒中断，请检查背包"));
        }
        loan=null; unpacking=allowUnpack=cancelling=false;
        batch.clear(); batchTotal=batchDone=0;
        // Cancelled local click predictions are not a confirmed server snapshot.
        looseTargets=Collections.emptyIterator();
        route=null;
        stopRemote();
        travel.cancel(client);
        next();
        targets.clear(); key=null; scan=null; whole=false;
        prefs.automation.release(STORE);
        note=text;
        cache.save();
        if(view!=null && ScreenCompat.current(client)==view) view.refresh();
    }
    boolean cancel() {
        if(loan!=null) { cancelling=true; return false; }
        if(busy()) finish(t("ui.stopped_2","已停止"));
        return true;
    }
    boolean showBoxes() { return prefs.store.showBoxes; }
    boolean quick() { return prefs.store.quickShulker; }
    void toggleBoxes() { prefs.store.showBoxes=!prefs.store.showBoxes; saveBoxes=true; }
    void savePreferences() { if(saveBoxes && prefs.save()) saveBoxes=false; }
    StoreIndex index() { return scan!=null?scan.index:cache.index(warehouse); }
    boolean busy() { return scan!=null || key!=null; }
    String status() {
        if(scan!=null) return (handshake?t("ui.connecting_to_servux","连接 Servux"):remote?t("ui.servux_sync","Servux 同步"):
            travel.moving() || walk.moving()?t("ui.moving","移动中"):t("ui.reading_barrels_2","读取木桶"))+"  "+(scan.index.size+missed)+" / "+total;
        if(loan!=null) return cancelling?t("ui.stopping_returning_shulker","停止中 · 正在归还潜影盒"):
            switch(loan.phase) { case OPEN,WAIT,EXTRACT -> t("ui.unpacking_shulker","拆盒取货"); default -> t("ui.returning_shulker","归还潜影盒"); };
        if(key!=null) return (travel.moving() || walk.moving()?t("ui.moving","移动中"):deposit?t("ui.depositing","存入中"):t("ui.withdrawing","取出中"))+"  "+moved+" / "+wanted;
        return note;
    }
    List<StoreCache.Barrel> barrels() {
        return cache.barrels.values().stream().filter(b->b.warehouse()==warehouse).toList();
    }
    void submit(Stock stock,boolean put,int quantity) {
        if(busy() || quantity<=0 || !claim()) return;
        start(stock,put,quantity);
    }
    void submitBatch(Map<Stock,Integer> orders) {
        if(busy() || orders.isEmpty()) return;
        orders.forEach((s,n)->{if(n>0) batch.add(Map.entry(s,n));});
        batchTotal=batch.size(); batchDone=0;
        if(batchTotal>0) {
            if(claim()) startBatchItem();
            else { batch.clear(); batchTotal=0; }
        }
    }
    private boolean claim() {
        if(client.level!=level || client.player!=owner || !owner.isAlive() || owner.isSpectator()
            || owner.containerMenu!=owner.inventoryMenu || !owner.inventoryMenu.getCarried().isEmpty()
            || ScreenCompat.current(client)!=view || prefs.active("soul")) {
            note=t("ui.return_to_player_view_and_close_other_containers","请先回到玩家视角并关闭其他容器");
            return false;
        }
        if(prefs.automation.acquire(STORE)) return true;
        note=t("ui.another_task_is_handling_items","其他自动化任务正在操作物品");
        return false;
    }
    private void startBatchItem() {
        var order=batch.remove();
        start(order.getKey(),true,order.getValue());
    }
    private void start(Stock stock,boolean put,int quantity) {
        var inv=client.player.getInventory();
        int boxes=put || showBoxes()?0:Math.min(quantity/stock.perBox(),index().full.getOrDefault(stock,0));
        boxedUnits=boxes*stock.perBox();
        whole=boxes>0;
        wanted=whole?quantity:Math.min(quantity,stock.player(inv,!put));
        if(whole) {
            int rest=quantity-boxedUnits;
            int reserve=rest>index().loose.getOrDefault(stock,0)?1:0;
            if(Stock.freeSlots(inv)<boxes+reserve || stock.player(inv,true)-(boxes+reserve)*stock.sample().getMaxStackSize()<rest) {
                finish(t("ui.not_enough_inventory_space","背包空间不足")); return;
            }
        }
        if(wanted<=0) { finish(put?t("ui.item_not_in_inventory","背包中没有该物品"):t("ui.inventory_full","背包已满")); return; }
        key=stock; deposit=put; moved=missed=planned=0;
        allowUnpack=!whole && !put && quick() && !showBoxes();
        if(route==null) route=new StoreRoute(cache.barrels.keySet(),owner.blockPosition(),owner.getDirection(),prefs.store.aisleAxis);
        if(whole) {
            queuePickup(index().positions(key,true));
            return;
        }
        queueLoose(stock,put);
    }
    private void queueLoose(Stock stock,boolean put) {
        if(put) looseTargets=index().targets(stock,true,client.player.blockPosition());
        else queuePickup(index().loosePositions(stock));
        if(!looseTargets.hasNext() && targets.isEmpty() && !allowUnpack && batchTotal==0)
            finish(put?t("ui.barrels_full","木桶已满"):t("ui.out_of_stock","没有库存"));
    }
    private void queuePickup(Collection<BlockPos> positions) {
        targets.addAll(positions);
        double reach=BarrelBuilder.reach(client,prefs);
        var eye=owner.getEyePosition();
        route.orderPickup(targets,owner.blockPosition(),p->level.hasChunkAt(p)
            && StoreWalk.barrelHit(owner,eye,p,reach,route)!=null);
    }
}
