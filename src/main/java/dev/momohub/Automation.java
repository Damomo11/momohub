package dev.momohub;

/**
 * Client-thread arbitration for operations using the player's hands, menu or movement.
 * acquire spans ticks, use is for a single action. A completed action keeps the rest
 * of its tick so that another module never clicks against its local prediction.
 */
public final class Automation {
    public enum Task { TRADE, VAULT, CROSSBOW, STORE, BUILDER, BEACON, CARPET, TRIDENT }
    private Task owner, used;
    private Object world, player;

    public void beginTick(Object world, Object player) {
        if(this.world!=world || this.player!=player) reset();
        this.world=world;
        this.player=player;
        used=null;
    }

    public void reset() {
        owner=used=null;
        world=player=null;
    }

    public boolean owns(Task task) { return owner==task; }

    public boolean available(Task task) {
        return (owner==null || owner==task) && (used==null || used==task);
    }

    public boolean use(Task task) {
        if(!available(task)) return false;
        used=task;
        return true;
    }

    public boolean acquire(Task task) {
        if(!use(task)) return false;
        owner=task;
        return true;
    }

    public void release(Task task) {
        if(owner==task) {
            owner=null;
            used=task;
        }
    }
}
