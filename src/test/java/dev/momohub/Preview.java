package dev.momohub;

import dev.momohub.ui.*;
import dev.momohub.update.Updates;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.nio.file.*;
import javax.imageio.ImageIO;

public final class Preview {
    private static final Path DIR=Path.of("build/previews");
    private static final Preferences PREFS=new Preferences();
    private static final Hub HUB=new Hub(PREFS,new Updates(null,null),()->{});
    private static final BufferedImage canvas=new BufferedImage(Hub.CANVAS_W,Hub.CANVAS_H,BufferedImage.TYPE_INT_ARGB);
    private static final BufferedImage atlas=Snowfall.atlas();
    public static void main(String[] args) throws Exception {
        Files.createDirectories(DIR);
        render("overview");
        click(141,551);
        render("store-settings");
        HUB.escape();
        HUB.paint(canvas);
        click(361,269);
        click(708,312);
        click(312,269);
        click(274,269);
        HUB.capture("Ctrl+G");
        render("example");
        if(args.length>0 && args[0].equals("video")) video();
        HUB.click(74,269,0);
        HUB.drag(478,312);
        render("drag");
        HUB.release(478,312,0);
        render("sorted");
        PREFS.resetOrder(); HUB.paint(canvas);
        click(671,112);
        render("settings");
        click(568,272);
        render("capture");
        HUB.escape();
        HUB.paint(canvas);
        click(210,190);
        render("updates");
        click(435,112);
        click(133,478);
        render("detail");
        HUB.escape();
        HUB.paint(canvas);
        click(513,269);
        render("carpet-print");
        click(203,245);
        render("carpet-maps");
        click(313,245);
        render("carpet-advanced");
        HUB.escape();
        HUB.paint(canvas);
        click(177,340);
        render("ghast-controls");
        click(320,245);
        render("ghast-keys");
        HUB.escape();
        HUB.paint(canvas);
        click(583,312);
        render("trade-targets");
        click(612,312);
        click(401,262);
        HUB.scroll(430,312,-3);
        render("multichoice");
        HUB.escape(); HUB.paint(canvas);
        click(677,367);
        HUB.type("6.5");
        render("inline");
        HUB.escape(); HUB.paint(canvas);
        HUB.click(407,377,1);
        render("reset-menu");
        HUB.escape(); HUB.paint(canvas);
        click(211,245);
        render("trade-drop");
        click(318,245);
        render("trade-advanced");
        click(425,245);
        render("trade-keys");
        HUB.escape();
        HUB.paint(canvas);
        click(229,405);
        render("vault-display");
        click(211,245);
        render("vault-tracer");
        click(318,245);
        render("vault-excluded");
        click(425,245);
        render("vault-refresh");
        click(488,245);
        render("vault-auto");
        click(674,532);
        render("vault-groups");
        HUB.type("wl");
        render("vault-search");
        click(683,156);
        click(340,279);
        click(340,359);
        click(340,399);
        click(340,439);
        render("vault-copper");
        click(701,121);
        HUB.escape(); HUB.paint(canvas);
        click(641,245);
        render("vault-keys");
        HUB.escape();
        HUB.paint(canvas);
        click(583,405);
        render("crossbow");
        HUB.escape();
        HUB.paint(canvas);
        click(546,478);
        render("soul");
        click(318,245);
        render("soul-reach");
        click(641,245);
        render("soul-keys");
        HUB.escape();
        HUB.paint(canvas);
        click(133,478);
        render("reply");
        click(608,532);
        render("reply-preview");
        if(args.length>0 && args[0].equals("icon"))
            ImageIO.write(Art.icon(),"png",Path.of("src/main/resources/assets/momohub/icon.png").toFile());
    }
    private static void click(int x,int y) {
        if(!HUB.click(x,y,0)) throw new AssertionError(x+","+y);
        HUB.release(x,y,0);
        HUB.paint(canvas);
    }
    private static void render(String name) throws Exception {
        HUB.paint(canvas);
        var frame=new BufferedImage(Hub.CANVAS_W,Hub.CANVAS_H,BufferedImage.TYPE_INT_ARGB);
        compose(frame,Hub.PAD,1.5);
        ImageIO.write(frame,"png",DIR.resolve(name+".png").toFile());
    }
    private static void compose(BufferedImage frame,int pad,double seconds) {
        Graphics2D g=frame.createGraphics();
        g.translate(pad,pad);
        g.drawImage(canvas,-Hub.PAD,-Hub.PAD,null);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        if(HUB.snowVisible()) Snowfall.frame(seconds,(x,y,size,layer,level)->{
            int t=Snowfall.TILE, u=level*t, v=layer*t;
            g.translate(x,y);
            g.drawImage(atlas,0,0,size,size,u,v,u+t,v+t,null);
            g.translate(-x,-y);
        });
        g.dispose();
    }
    private static void video() throws Exception {
        var frame=new BufferedImage(Hub.WIDTH,Hub.HEIGHT,BufferedImage.TYPE_3BYTE_BGR);
        var encoder=new ProcessBuilder("ffmpeg","-hide_banner","-loglevel","error","-y",
            "-f","rawvideo","-pixel_format","bgr24","-video_size",Hub.WIDTH+"x"+Hub.HEIGHT,
            "-framerate","30","-i","pipe:0","-c:v","libx264","-pix_fmt","yuv420p","-crf","16",
            "-movflags","+faststart",DIR.resolve("snowfall.mp4").toString())
            .redirectError(ProcessBuilder.Redirect.INHERIT).start();
        try(var input=encoder.getOutputStream()) {
            for(int i=0;i<240;i++) {
                compose(frame,0,i/30.0);
                input.write(((DataBufferByte)frame.getRaster().getDataBuffer()).getData());
            }
        }
        if(encoder.waitFor()!=0) throw new java.io.IOException("FFmpeg failed");
    }
}
