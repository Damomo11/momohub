package dev.momohub.ui;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.nio.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PanelPixelsTest {
    @Test void onlyChangedPixelsAreConvertedAndPackedWithoutRowPadding() {
        var image=new BufferedImage(5,3,BufferedImage.TYPE_INT_ARGB);
        image.setRGB(2,1,0xAA123456);
        image.setRGB(3,2,0xFF770011);
        var nativePixels=IntBuffer.allocate(15);
        nativePixels.put(4,77);
        var region=new Rectangle(2,1,2,2);
        PanelPixels.convert(image,nativePixels,region);
        assertEquals(77,nativePixels.get(4));
        assertEquals(0xAA563412,nativePixels.get(7));
        assertEquals(0xFF110077,nativePixels.get(13));
        var data=PanelPixels.pack(nativePixels,5,region).order(ByteOrder.nativeOrder()).asIntBuffer();
        assertEquals(4,data.remaining());
        assertEquals(0xAA563412,data.get(0));
        assertEquals(0xFF110077,data.get(3));
    }

    @Test void hoverPaintReportsPhysicalTextureDamageAndRecreatesIdenticalPanel() {
        var hub=new Hub(new dev.momohub.Preferences(),new dev.momohub.update.Updates(null,null),()->{});
        var img=new BufferedImage(1679,1112,BufferedImage.TYPE_INT_ARGB);
        var full=new Rectangle(0,0,img.getWidth(),img.getHeight());
        assertEquals(full,hub.paintRegion(img));
        var before=img.getRGB(0,0,img.getWidth(),img.getHeight(),null,0,img.getWidth());
        hub.move(641,112);
        var r=hub.paintRegion(img);
        assertTrue(full.contains(r));
        assertTrue(r.width*r.height<full.width*full.height/4);
        int changed=0;
        for(int y=0;y<img.getHeight();y++) for(int x=0;x<img.getWidth();x++)
            if(before[y*img.getWidth()+x]!=img.getRGB(x,y)) {
                assertTrue(r.contains(x,y)); changed++;
            }
        assertTrue(changed>0);
    }

    private StorePanel.State state(int barrels,String message) {
        return new StorePanel.State(false,0,0,0,barrels,-1,java.util.List.of(),null,0,0,
            dev.momohub.store.StoreAmount.NONE,0,0,message,true,true,0,0,"");
    }

    @Test void updatingProgressAtFractionalScaleMatchesFullRender() {
        int w=1581,h=1017;
        var background=StorePanel.background(w,h);
        var actual=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
        var expected=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
        var query=new LineEdit();
        var amount=new LineEdit();
        StorePanel.paint(actual,background,state(10000,"正在同步仓库 9999 / 10000"),query,amount);
        var next=state(3,"完成");
        var area=StorePanel.paintFooter(actual,background,next);
        StorePanel.paint(expected,background,next,query,amount);
        assertTrue(area.width*area.height<w*h/10);
        assertArrayEquals(expected.getRGB(0,0,w,h,null,0,w),actual.getRGB(0,0,w,h,null,0,w));
    }
}
