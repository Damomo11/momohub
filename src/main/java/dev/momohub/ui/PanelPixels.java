package dev.momohub.ui;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;

/** Panel images are contiguous TYPE_INT_ARGB. NativeImage stores RGBA bytes. */
public final class PanelPixels {
    private PanelPixels() {}

    public static void convert(BufferedImage source,IntBuffer target,Rectangle area) {
        int[] argb=((DataBufferInt)source.getRaster().getDataBuffer()).getData();
        for(int row=area.y;row<area.y+area.height;row++) {
            int start=row*source.getWidth()+area.x;
            for(int i=start;i<start+area.width;i++) {
                int c=argb[i];
                target.put(i,(c&0xFF00FF00)|((c&255)<<16)|((c>>>16)&255));
            }
        }
    }

    // The command encoder consumes tightly packed rows. Reuse the staging buffer on the render thread.
    private static final ThreadLocal<ByteBuffer> scratch=new ThreadLocal<>();
    public static ByteBuffer pack(IntBuffer pixels,int stride,Rectangle area) {
        int bytes=area.width*area.height*Integer.BYTES;
        ByteBuffer buffer=scratch.get();
        if(buffer==null || buffer.capacity()<bytes) {
            buffer=ByteBuffer.allocateDirect(Integer.highestOneBit(Math.max(1,bytes-1))*2)
                .order(ByteOrder.nativeOrder());
            scratch.set(buffer);
        }
        buffer.clear().limit(bytes);
        IntBuffer out=buffer.asIntBuffer();
        for(int y=0;y<area.height;y++)
            out.put(y*area.width,pixels,(area.y+y)*stride+area.x,area.width);
        return buffer;
    }
}
