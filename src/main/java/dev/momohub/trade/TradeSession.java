package dev.momohub.trade;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.UUID;

/** Ownership of one automated merchant open. Container ids are reused across sessions. */
public final class TradeSession {
    private final HashSet<UUID> seen=new HashSet<>();
    private final ArrayList<UUID> queue=new ArrayList<>();
    private Object connection, player, menu;
    private boolean pending;
    private int dropTicks, manualTicks;

    public boolean attach(Object connection,Object player) {
        if(this.connection==connection && this.player==player) return false;
        this.connection=connection;
        this.player=player;
        clear();
        return true;
    }

    public void clear() {
        pause();
        queue.clear();
        seen.clear();
        manualTicks=0;
    }

    public void pause() {
        cancel();
        dropTicks=0;
    }

    // A manual merchant open can still be in flight when the next client tick begins.
    public void manualUse() {
        cancel();
        manualTicks=20;
    }

    public boolean waitForManualUse() {
        if(manualTicks==0) return false;
        manualTicks--;
        return true;
    }

    public boolean enqueue(UUID id) { return seen.add(id) && queue.add(id); }
    public int size() { return queue.size(); }
    public UUID target(int index) { return queue.get(index); }
    public boolean pending() { return pending; }

    public void request() {
        menu=null;
        pending=true;
    }

    public void opened(Object merchantMenu) {
        if(!pending) return;
        if(merchantMenu==null || (menu!=null && menu!=merchantMenu)) cancel();
        else menu=merchantMenu;
    }

    public boolean consume(Object currentMenu,int currentId,int packetId) {
        if(!pending || menu==null || currentMenu!=menu || currentId!=packetId) return false;
        cancel();
        return true;
    }

    public void cancel() {
        pending=false;
        menu=null;
    }

    public void delayDrop() { dropTicks=5; }
    public boolean dropDue() { return dropTicks>0 && --dropTicks==0; }
}
