package dev.momohub.store;

/** Singles and sealed boxes have independent capacity limits. */
public record StoreAmount(int singles,int perBox,int boxes,int room,int loose,int stock) {
    public StoreAmount(int singles,int perBox,int boxes) {
        this(singles,perBox,boxes,singles,0,Math.max(singles,perBox*boxes));
    }
    public static final StoreAmount NONE=new StoreAmount(0,1,0);
    private int limit(int count) {
        if(count==0) return singles;
        int stack=perBox/27;
        int left=Math.max(0,room-count*stack);
        // Only unpacking needs a temporary slot. Loose stacks can use the entire remaining space.
        int remainder=Math.min(singles,Math.max(Math.min(loose,left),left-stack));
        return Math.min(stock,count*perBox+remainder);
    }
    public int maximum() { return limit(boxes); }
    public int whole(int n) { return n>0?Math.min(n/perBox,boxes):0; }
    public boolean allowed(int n) { return n>0 && n<=limit(whole(n)); }
    public int step(int n,int direction) {
        if(allowed(n+direction)) return n+direction;
        if(direction>0 && n<maximum()) return (n/perBox+1)*perBox;
        if(direction<0 && n>1) {
            int previous=limit(whole(n-1));
            return previous==0 && boxes>0?perBox:previous;
        }
        return n;
    }
}
