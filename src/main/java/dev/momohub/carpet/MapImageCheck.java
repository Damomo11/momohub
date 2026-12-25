package dev.momohub.carpet;

/** One scale-zero map, in vanilla x + 128*z order. Zero marks unprinted cells. */
public final class MapImageCheck {
    public enum Decision { WAIT, LOCK, REDRAW }
    public static final int SIZE=128;
    private final byte[] expected;
    private long retryAt;
    private int differences;

    public MapImageCheck(byte[] expected) {
        if(expected.length!=SIZE*SIZE) throw new IllegalArgumentException("Invalid projection size");
        this.expected=expected.clone();
        for(byte pixel:expected) if(pixel!=0) return;
        throw new IllegalArgumentException("No carpet in projection");
    }

    public int differences() { return differences; }

    public Decision inspect(byte[] colors,long nowMillis) {
        int wrong=0;
        if(colors==null || colors.length!=expected.length) wrong=-1;
        else for(int i=0;i<expected.length;i++) {
            if(expected[i]==0) continue;
            // Vanilla's two shade bits depend on the block to the north. Its height
            // is known only where both pixels belong to the same flat carpet layer.
            int mask=i>=SIZE && expected[i-SIZE]!=0?0xff:0xfc;
            if(((colors[i]^expected[i])&mask)!=0) wrong++;
        }
        if(wrong!=0 && differences==0) retryAt=nowMillis+5000;
        differences=wrong;
        if(wrong==0) return Decision.LOCK;
        return nowMillis>=retryAt?Decision.REDRAW:Decision.WAIT;
    }
}
