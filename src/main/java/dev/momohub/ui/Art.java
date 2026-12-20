package dev.momohub.ui;

import java.awt.image.BufferedImage;
import java.io.IOException;
import javax.imageio.ImageIO;

public final class Art {
    private static class Scene {
        static final BufferedImage SNOW=read();
        static BufferedImage read() {
            try(var input=Art.class.getResourceAsStream("/assets/momohub/winter.jpg")) {
                return ImageIO.read(input);
            } catch(IOException e) { throw new IllegalStateException(e); }
        }
    }
    public static void preload() {
        Thread.ofPlatform().daemon().name("MomoHub backdrop").start(()->{
            Scene.SNOW.getWidth();
            Pen p=new Pen(new BufferedImage(180,50,BufferedImage.TYPE_INT_ARGB));
            p.title("功能",0,20,20,0xffffff);
            p.title("MomoHub",0,20,20,0xffffff);
            p.g.dispose();
        });
    }
    static void backdrop(Pen p) { p.g.drawImage(Scene.SNOW,0,0,Hub.WIDTH,Hub.HEIGHT,null); }

    // Hand-pixelled pumpkin pie with a fluted crust and a cut face.
    private static final String[] PIE={
        "....................",
        "........#######.....",
        "......##yyoyyyo##...",
        "....##yoaaaaaaooy#..",
        "...#yyoaawwwaaaaoo#.",
        "..#yoaawwccwwaaaao#.",
        ".#yoaaawwwwwoaaaao#.",
        ".#oaaaaaoooaaaaaao#.",
        ".#yooaaaaaaaaaaooy#.",
        ".#byyoooooooooyyob#.",
        ".#obcyyyyyyyyycbb#..",
        ".#boobcccccccbbob#..",
        "..#booorrrrrrobb#...",
        "...##booooooob##....",
        ".....#########......",
        "...................."
    };
    public static BufferedImage icon() {
        var out=new BufferedImage(160,160,BufferedImage.TYPE_INT_ARGB);
        int[] colors={0xFF4A2826,0xFFFFD884,0xFFF49C3B,0xFFE86A19,0xFFFFF4DB,0xFFF9BC61,0xFF9C451B,0xFFDA5B16};
        for(int row=0;row<PIE.length;row++) for(int col=0;col<PIE[row].length();col++) {
            int n="#yoawcbr".indexOf(PIE[row].charAt(col));
            if(n>=0) for(int y=0;y<8;y++) for(int x=0;x<8;x++) out.setRGB(col*8+x,16+row*8+y,colors[n]);
        }
        return out;
    }
    private static final BufferedImage PIE_ICON=icon();
    static void pie(Pen p,int x,int y,int size) { p.g.drawImage(PIE_ICON,x,y,size,size,null); }
}
