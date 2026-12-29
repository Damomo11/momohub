package dev.momohub.ui;

import static dev.momohub.Texts.t;

import dev.momohub.plugin.Atlas.Point;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.List;
import static dev.momohub.ui.Pen.*;
import static dev.momohub.ui.Glyph.*;

public final class IslandArt {
    public static final int WIDTH=456, HEADER=64, ROW=48, MAX=5;
    public static final int INK=0x122C4B, BLUE=0x095EA9, SOFT=0x2A4767;
    public static final int SKIP_HIT=10, COPY_HIT=20;
    private static final int COORDS_LEFT=178, COORDS_RIGHT=344, SKIP_LEFT=399;
    public static int height(int count) { return HEADER+Math.min(count,MAX)*ROW+(count==0?0:12); }
    public static int hit(double x,double y,int visibleStops) {
        if(x<0 || x>=WIDTH || y<0) return -1;
        if(y<HEADER) return x>SKIP_LEFT?-3:-2;
        int row=(int)((y-HEADER)/ROW);
        if(row>=Math.min(MAX,visibleStops)) return -1;
        if(x>SKIP_LEFT) return SKIP_HIT+row;
        if(x>=COORDS_LEFT && x<COORDS_RIGHT) return COPY_HIT+row;
        return row;
    }
    public static void draw(BufferedImage frame,List<Point> stops,double x,double z,double yaw,int offset,int hover,boolean expanded) {
        draw(frame,stops,x,z,yaw,offset,hover,expanded,1.0);
    }
    public static void draw(BufferedImage frame,List<Point> stops,double x,double z,double yaw,int offset,int hover,boolean expanded,double progress) {
        draw(frame,stops,x,z,yaw,offset,hover,expanded,progress,"");
    }
    public static void draw(BufferedImage frame,List<Point> stops,double x,double z,double yaw,int offset,int hover,
                            boolean expanded,double progress,String projection) {
        Pen p=new Pen(frame);
        Graphics2D g=p.g;
        g.setComposite(AlphaComposite.Clear);g.fillRect(0,0,frame.getWidth(),frame.getHeight());
        g.setComposite(AlphaComposite.SrcOver);
        g.scale(frame.getWidth()/(double)WIDTH,frame.getWidth()/(double)WIDTH);
        int h=height(expanded?stops.size():0);
        double glow=WIDTH*(0.32+0.28*Math.sin(Math.toRadians(yaw)) + 0.64*(1-progress));
        double bottom=expanded?HEADER+(h-HEADER)*progress:h;
        var shape=round(3,3,WIDTH-6,bottom-6,29);
        p.line(shape,alpha(0x0D2343,28),5);
        p.fill(shape,new LinearGradientPaint(0,0,0,h,new float[]{0,.19f,.7f,1},
            new Color[]{alpha(0xFAFEFF,187),alpha(0xE5F4FF,160),alpha(0xDBEAFF,145),alpha(0xFCF8FF,176)}));
        var clip=g.getClip();
        g.clip(shape);
        // Soft moving caustic and a second, inverted reflection along the lower rim.
        p.fill(shape,new RadialGradientPaint((float)glow,0,153,
            new float[]{0,.65f,1},new Color[]{alpha(0xFFFFFF,121),alpha(0xD6FFFF,41),alpha(0xCBDCFF,0)}));
        p.fill(shape,new RadialGradientPaint((float)(WIDTH-glow),h+14,123,
            new float[]{0,1},new Color[]{alpha(0xFFDFFF,90),alpha(0xBBE1FF,0)}));
        p.line(shape,new GradientPaint(0,3,alpha(0xFFFFFF,155),0,h/2f,alpha(0x98C7FF,23),true),9);
        p.line(shape,new LinearGradientPaint(0,0,WIDTH,h,new float[]{0,.23f,.54f,.77f,1},
            new Color[]{alpha(0xFFFFFF,250),alpha(0xFFFFFF,118),alpha(0xFFFFFF,240),alpha(0xD8F9FF,115),alpha(0xFFFFFF,244)}),3);
        p.line(round(7,7,WIDTH-14,bottom-14,25),alpha(0xFFFFFF,92),1);
        var current=stops.getFirst();
        double dx=current.x()-x,dz=current.z()-z;
        p.fill(oval(13,11,42,42),new GradientPaint(18,11,col(0x54CCFE),48,53,col(0x2561DA)));
        p.line(oval(13,11,42,42),alpha(0xFFFFFF,225),1.6);
        p.fill(oval(20,14,28,13),new GradientPaint(20,14,alpha(0xFFFFFF,120),20,27,alpha(0xFFFFFF,0)));
        var transform=g.getTransform();
        g.rotate(Math.atan2(-dx,dz)-Math.toRadians(yaw),34,32);
        p.fill(poly(34,17,45,43,34,38,23,43),0xFFFFFF);
        g.setTransform(transform);
        p.title(p.fit(current.name(),163,20,true),66,31,20,INK);
        p.center(Math.round(current.distance(x,z))+" m",288,projection.isEmpty()?31:24,20,BLUE);
        if(!projection.isEmpty()) p.center(t("plugin.coords_for_dimension","%s换算",projection),288,46,12,SOFT);
        if(expanded) {
            DOWN.at(p,376,32,21,hover==-2?BLUE:INK);
            X.at(p,421,32,21,hover==-3?BLUE:INK);
        } else {
            p.fill(round(366,14,71,36,18),alpha(0xFFFFFF,115));
            p.center(""+stops.size(),389,31,stops.size()>99?15:18,INK);
            DOWN.at(p,416,32,17,SOFT);
        }
        if(expanded) for(int i=0;i<Math.min(MAX,stops.size()-offset);i++) {
            var q=stops.get(i+offset);
            int y=HEADER+i*ROW+ROW/2;
            boolean copying=hover==i+COPY_HIT;
            p.fill(round(21,y-24,410,1,0),alpha(0xFFFFFF,122));
            if(hover==i || hover==i+SKIP_HIT) p.fill(round(12,y-22,430,44,14),alpha(0xFFFFFF,124));
            p.center(""+(i+1+offset),34,y,16,BLUE);
            p.label(p.fit(q.name(),123,16,false),56,y,16,INK);
            if(copying) p.fill(round(COORDS_LEFT,y-15,COORDS_RIGHT-COORDS_LEFT,30,10),alpha(0xFFFFFF,160));
            p.label(p.fit(q.coords(),136,16,false),184,y,16,copying?BLUE:SOFT);
            COPY.at(p,330,y,14,copying?BLUE:SOFT);
            if(i+offset==0) CHECK.at(p,376,y,19,BLUE);
            else {
                p.fill(round(349,y-15,54,30,15),alpha(0xFFFFFF,hover==i?196:101));
                p.center(t("ui.priority","优先"),376,y,15,BLUE);
            }
            X.at(p,421,y,18,hover==i+SKIP_HIT?0xAD2B54:SOFT);
        }
        if(expanded && stops.size()>MAX) {
            double step=(double)(MAX*ROW)/stops.size();
            p.fill(round(445,HEADER+offset*step,3,step*MAX,2),alpha(INK,128));
        }
        g.setClip(clip);
        g.dispose();
    }
}
