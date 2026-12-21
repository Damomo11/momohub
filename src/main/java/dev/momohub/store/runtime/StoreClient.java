package dev.momohub.store.runtime;

import dev.momohub.Preferences;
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
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.inventory.ChestMenu;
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
    private int tick,timeout,total,done,missed;
    private boolean scanning,remote,handshake;
    private BlockPos current;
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
            if(s.client.screen==null && player.containerMenu==player.inventoryMenu && !s.busy()) {
                s.warehouse=barrel.warehouse();
                s.note="";
                s.show();
            }
            return InteractionResult.FAIL;
        });
    }
    private static void detach() {
        StoreServux.stop();
        if(live!=null) { live.cache.save(); live.savePreferences(); }
        live=null;
    }
    public static Vec2 walkInput() {
        var store=live;
        if(store==null || !store.walk.moving() || !prefs.active("store") || prefs.active("soul")
            || store.client.screen!=store.view || store.client.level!=store.level) return null;
        var player=store.client.player;
        return player!=null && player.isAlive() && !player.isSpectator() && player.containerMenu==player.inventoryMenu
            ?store.walk.input(player):null;
    }
    private StoreClient(Minecraft mc) {
        client=mc;
        level=mc.level;
        var local=mc.getSingleplayerServer();
        var server=mc.getCurrentServer();
        String host=local!=null?"local:"+local.getWorldPath(LevelResource.ROOT).normalize().toAbsolutePath():
            server!=null?server.ip.toLowerCase(Locale.ROOT):mc.getConnection().getConnection().getRemoteAddress().toString();
        cache=new StoreCache(directory,host+"\n"+mc.player.getUUID()+"\n"+level.dimension().identifier(),level.registryAccess());
    }

    public static int sync(int radius) {
        var client=Minecraft.getInstance();
        if(client.player==null || client.level==null || client.gameMode==null || client.player.isSpectator() || prefs.active("soul")) {
            client.gui.setOverlayMessage(Component.literal("请先回到玩家视角"),false);
            return 0;
        }
        if(live!=null && live.busy()) return 0;
        if(!prefs.active("store")) { prefs.toggle("store"); prefs.save(); }
        requested=Math.clamp(radius,1,128);
        return 1;
    }
    private static void tick(Minecraft client) {
        if(live!=null && client.level!=live.level) detach();
        if(client.level==null || client.player==null || client.gameMode==null) return;
        if(!prefs.active("store")) {
            requested=0;
            if(live!=null && live.busy()) live.finish("操作已停止");
            if(live!=null && client.screen==live.view && live.view!=null) client.setScreen(null);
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
                if(cache.unavailable()>0) message(cache.unavailable()+" 格物品暂不可识别，已保留原数据");
            }
            catch(RuntimeException ex) { broken=true; message("缓存读取失败，已保留原文件，请查看日志"); }
        }
        if(broken) {
            if(requested>0) message("缓存读取失败，已保留原文件，请查看日志");
            requested=0;
            return;
        }
        if(!ready) return;
        if(cache.hadError()) message("木桶缓存读写失败，请检查本地文件");
        if(requested>0) {
            int radius=requested;
            requested=0;
            if(client.player.containerMenu==client.player.inventoryMenu && client.player.isAlive()) scan(radius);
            else message("请先关闭容器");
        }
        if(!busy()) {
            if(client.screen!=view) view=null;
            return;
        }
        if(client.screen!=view || !client.player.isAlive() || client.player.isSpectator() || prefs.active("soul")) {
            finish("已停止");
            return;
        }
        if(remote) { pump(); return; }
        if(current==null) {
            current=targets.poll();
            if(current==null) {
                if(!unpacking && allowUnpack && moved<wanted) {
                    unpacking=true;
                    var origin=client.player.blockPosition();
                    index().positions(key,false).stream().sorted(Comparator.comparingDouble(origin::distSqr)).forEach(targets::add);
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
                returnBox("取盒未确认，请检查背包");
            }
            return;
        }
        if(opened!=null) {
            if(client.player.containerMenu!=opened) { finish("木桶已关闭，请重试"); return; }
            if(received) handleMenu();
            else if(tick>=timeout) {
                if(loan!=null && loan.phase==BoxTransfer.Phase.EXTRACT) returnBox("未收到盒内数据");
                else finish("未收到木桶数据");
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
                    } else returnBox(restored?"服务器未开启快捷潜影盒":"开盒未确认，请检查物品");
                } else if(confirm || loan!=null) finish("未确认本次存取，请重新同步");
                else skip();
            }
            return;
        }
        if(client.player.containerMenu!=client.player.inventoryMenu || !client.player.inventoryMenu.getCarried().isEmpty()) {
            finish("请先关闭其他容器");
            return;
        }
        if(!level.hasChunkAt(current) || !level.getBlockState(current).is(Blocks.BARREL)) {
            if(level.hasChunkAt(current)) cache.remove(current);
            skip(); return;
        }
        double reach=BarrelBuilder.reach(client,prefs);
        var hit=StoreWalk.barrelHit(client.player,client.player.getEyePosition(),current,reach);
        if(travel.moving() || hit==null) {
            if(prefs.store.cushion && !walk.moving() && travel.step(client,current,reach)) return;
            if(!walk.step(client,current,reach)) skip();
            return;
        }
        walk.stop();
        // A delayed verification must not leave a completed transfer out of the disk snapshot.
        timeout=tick+(confirm || loan!=null?120:50);
        internal=true;
        try {
            client.gameMode.useItemOn(client.player,InteractionHand.MAIN_HAND,hit);
        } finally { internal=false; }
    }

    private void message(String text) {
        client.gui.setOverlayMessage(Component.literal("木桶仓库 · "+text),false);
    }
    private void show() {
        view=new StoreScreen(this,prefs.scale);
        client.setScreen(view);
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
        found.sort(Comparator.comparingDouble(origin::distSqr));
        warehouse=found.stream().map(cache.barrels::get).filter(Objects::nonNull)
            .map(StoreCache.Barrel::warehouse).findFirst().orElse(origin.asLong());
        for(var p:new ArrayList<>(cache.barrels.keySet()))
            if(p.distSqr(origin)<=r2 && level.hasChunkAt(p) && !level.getBlockState(p).is(Blocks.BARREL)) cache.remove(p);
        targets.addAll(found);
        scanning=true;
        total=targets.size(); done=missed=0;
        note="";
        show();
        if(total==0) { finish("范围内没有木桶"); return; }
        remote=prefs.store.servux && StoreServux.start();
        handshake=remote;
        timeout=remote?tick+65:0;
    }
    private void pump() {
        if(handshake && tick<timeout) return;
        if(handshake) {
            if(StoreServux.nextChannel()) timeout=tick+65;
            else stopRemote();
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
            if(!StoreServux.request(pos)) { stopRemote(); return; }
        }
        if(targets.isEmpty() && sent.isEmpty()) {
            if(!fallback.isEmpty() && StoreServux.nextChannel()) {
                targets.addAll(fallback); fallback.clear();
                handshake=true; timeout=tick+65;
            } else stopRemote();
        }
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
            s.cache.update(pos,s.warehouse,StoreCache.items(s.level.registryAccess(),tag));
            s.done++;
        } catch(RuntimeException badData) { s.fallback.add(pos); }
    }

    public static boolean hide(Screen screen) {
        var s=live;
        if(s==null) return false;
        if(screen==null && s.client.screen==s.view) {
            if(s.closing) return true;
            // Some servers explicitly close the old barrel screen before opening the box.
            if(s.loan!=null && s.loan.phase==BoxTransfer.Phase.WAIT && s.client.player!=null
                && s.loan.clickMenu!=s.client.player.inventoryMenu
                && s.client.player.containerMenu==s.client.player.inventoryMenu) return true;
        }
        if(!s.busy() || s.current==null || s.timeout==0 || s.opened!=null || s.client.screen!=s.view) return false;
        if(s.loan!=null && s.loan.phase==BoxTransfer.Phase.WAIT) {
            if(!(screen instanceof AbstractContainerScreen<?> box) || box.getMenu().slots.size()!=63
                || !(box.getMenu() instanceof ShulkerBoxMenu || box.getMenu() instanceof ChestMenu)) return false;
            s.opened=box.getMenu(); s.loan.phase=BoxTransfer.Phase.EXTRACT;
            return true;
        }
        if(!(screen instanceof ContainerScreen container) || container.getMenu().getRowCount()!=3) return false;
        // Do not send inventory clicks to unrelated three-row menus opened by server plugins.
        if(screen.getTitle().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents title
            && !title.getKey().equals("container.barrel")) return false;
        s.opened=container.getMenu();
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
        opened=null; received=false; timeout=0;
    }

    private void handleMenu() {
        if(!opened.getCarried().isEmpty() || !level.getBlockState(current).is(Blocks.BARREL)) {
            finish("容器状态已改变"); return;
        }
        var stacks=Stock.read(opened);
        if(unpacking) { handleBox(stacks); return; }
        if(scanning) {
            cache.update(current,warehouse,stacks);
            done++;
            next();
            return;
        }
        int actual=whole?stacks.stream().filter(key::fullBox).mapToInt(ItemStack::getCount).sum()*key.perBox():key.count(stacks);
        if(confirm) {
            cache.update(current,warehouse,stacks);
            int delta=deposit?actual-before:before-actual;
            if(delta!=planned) { finish("物品数量已变化，请核对库存"); return; }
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
        if(planned==0 && whole && client.player.getInventory().getFreeSlot()<0) finish(result()+" · 背包已满");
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
            if(cancelling || loan.extract(client,opened)) returnBox(loan.error);
            return;
        }
        cache.update(current,warehouse,stacks);
        if(loan==null) {
            if(!containsPacked(stacks)) { next(); return; }
            loan=BoxTransfer.take(client,opened,key,wanted-moved);
            if(loan==null) { finish(result()+" · 拆盒需预留空位"); return; }
            if(!openBoxInBarrelView) closeMenu();
        } else if(loan.phase==BoxTransfer.Phase.RETURN) {
            if(!loan.putBack(client,opened)) { finish("盒子未放回，请检查背包"); return; }
            closeMenu();
        } else if(loan.phase==BoxTransfer.Phase.VERIFY) {
            if(!loan.verified(client,stacks)) { finish("回盒未确认，请检查木桶"); return; }
            moved+=loan.extracted;
            String reason=loan.error;
            loan=null;
            if(cancelling || !reason.isEmpty()) { finish(cancelling?"已停止，盒子已放回":reason); return; }
            if(moved>=wanted) complete();
            else if(!containsPacked(stacks)) next();
        }
    }
    private void complete() {
        if(batchTotal>0) {
            if(moved==wanted) batchDone++;
            if(!batch.isEmpty()) { next(); targets.clear(); startBatchItem(); return; }
            finish("已存入 "+batchDone+" / "+batchTotal+" 种物品"); return;
        }
        finish(result());
    }
    private void skip() {
        if(confirm || loan!=null) { finish("无法复核存取，请重新同步"); return; }
        missed++;
        next();
    }
    private void next() {
        walk.stop();
        closeMenu();
        current=null; confirm=false; planned=0;
    }
    private String result() {
        if(scanning) return "已同步 "+done+" 个木桶"+(missed==0?"":"，未读取 "+missed+" 个");
        return (deposit?"已存入 ":"已取出 ")+moved+" / "+wanted+
            (moved<wanted && missed>0?" · 部分木桶未能打开":"");
    }
    private void finish(String text) {
        if(loan!=null) {
            if(loan.phase==BoxTransfer.Phase.WAIT) restoreBoxClick();
            if(loan.phase!=BoxTransfer.Phase.VERIFY) message("回盒中断，请检查背包");
        }
        loan=null; unpacking=allowUnpack=cancelling=false;
        batch.clear(); batchTotal=batchDone=0;
        if(planned>0 && !confirm && opened!=null && client.player!=null && client.player.containerMenu==opened)
            cache.update(current,warehouse,Stock.read(opened));
        stopRemote();
        travel.cancel(client);
        next();
        targets.clear(); key=null; scanning=whole=false;
        note=text;
        cache.save();
        if(view!=null && client.screen==view) view.refresh();
    }
    boolean cancel() {
        if(loan!=null) { cancelling=true; return false; }
        if(busy()) finish("已停止");
        return true;
    }
    boolean showBoxes() { return prefs.store.showBoxes; }
    boolean quick() { return prefs.store.quickShulker; }
    void toggleBoxes() { prefs.store.showBoxes=!prefs.store.showBoxes; saveBoxes=true; }
    void savePreferences() { if(saveBoxes && prefs.save()) saveBoxes=false; }
    StoreIndex index() { return cache.index(warehouse); }
    boolean busy() { return scanning || key!=null; }
    String status() {
        if(scanning) return (handshake?"连接 Servux":remote?"Servux 同步":
            travel.moving() || walk.moving()?"移动中":"读取木桶")+"  "+(done+missed)+" / "+total;
        if(loan!=null) return cancelling?"停止中 · 正在归还潜影盒":
            switch(loan.phase) { case OPEN,WAIT,EXTRACT -> "拆盒取货"; default -> "归还潜影盒"; };
        if(key!=null) return (travel.moving() || walk.moving()?"移动中":deposit?"存入中":"取出中")+"  "+moved+" / "+wanted;
        return note;
    }
    List<StoreCache.Barrel> barrels() {
        return cache.barrels.values().stream().filter(b->b.warehouse()==warehouse).toList();
    }
    void submit(Stock stock,boolean put,int quantity) {
        if(busy() || quantity<=0) return;
        start(stock,put,quantity);
    }
    void submitBatch(Map<Stock,Integer> orders) {
        if(busy() || orders.isEmpty()) return;
        orders.forEach((s,n)->{if(n>0) batch.add(Map.entry(s,n));});
        batchTotal=batch.size(); batchDone=0;
        if(batchTotal>0) startBatchItem();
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
                finish("背包空间不足"); return;
            }
        }
        if(wanted<=0) { finish(put?"背包中没有该物品":"背包已满"); return; }
        key=stock; deposit=put; moved=missed=planned=0;
        allowUnpack=!whole && !put && quick() && !showBoxes();
        var origin=client.player.blockPosition();
        if(whole) {
            index().positions(key,true).stream().sorted(Comparator.comparingDouble(origin::distSqr)).forEach(targets::add);
            return;
        }
        queueLoose(stock,put);
    }
    private void queueLoose(Stock stock,boolean put) {
        var origin=client.player.blockPosition();
        cache.barrels.entrySet().stream().filter(e->e.getValue().warehouse()==warehouse)
            .filter(e->(put?stock.capacity(e.getValue().stacks()):stock.count(e.getValue().stacks()))>0)
            .sorted(Comparator.<Map.Entry<BlockPos,StoreCache.Barrel>>comparingInt(e->
                put && stock.count(e.getValue().stacks())==0?1:0).thenComparingDouble(e->origin.distSqr(e.getKey())))
            .forEach(e->targets.add(e.getKey()));
        if(targets.isEmpty() && !allowUnpack && batchTotal==0) finish(put?"木桶已满":"没有库存");
    }
}
