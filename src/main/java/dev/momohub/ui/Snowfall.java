package dev.momohub.ui;

import java.awt.image.BufferedImage;
import java.util.SplittableRandom;
import static java.lang.Math.*;

/** Positions use elapsed time so particle speed is independent of the game's frame rate. */
public final class Snowfall {
    public static final int TILE=32, LEVELS=16, LAYERS=3;
    private static final int[] COUNTS={205,115,37};
    private static final double[] SPEED={24,46,75};
    private static final double[] DIAMETER={5,9,17};
    private record Flake(double x,double y,double speed,double period,double phase,
                         double drift,int size,int layer) {}
    private static final Flake[] FLAKES=create();

    private static Flake[] create() {
        var random=new SplittableRandom(8517);
        Flake[] result=new Flake[COUNTS[0]+COUNTS[1]+COUNTS[2]];
        int index=0;
        for(int layer=0;layer<LAYERS;layer++) {
            for(int i=0;i<COUNTS[layer];i++) {
                result[index++]=new Flake(random.nextDouble(Hub.WIDTH),random.nextDouble(Hub.HEIGHT),
                    SPEED[layer]*random.nextDouble(.76,1.25),random.nextDouble(.72,1.56),
                    random.nextDouble(2*PI),random.nextDouble(.09,.29),
                    (int)round(DIAMETER[layer]*random.nextDouble(.78,1.36)),layer);
            }
        }
        return result;
    }

    @FunctionalInterface public interface Renderer {
        void draw(float left,float top,int size,int layer,int level);
    }

    public static void frame(double seconds,Renderer renderer) {
        double gust=sin(seconds*.61)*13+sin(seconds*.23)*21;
        for(Flake f:FLAKES) {
            double y=(f.y+seconds*f.speed)%Hub.HEIGHT;
            double phase=seconds*f.period+f.phase;
            double x=f.x-seconds*f.drift*f.speed+(gust+sin(phase)*12)*(.55+.36*f.layer);
            x-=floor(x/Hub.WIDTH)*Hub.WIDTH;
            double radius=f.size*.5;
            double edge=min(min(x,Hub.WIDTH-x),min(y,Hub.HEIGHT-y))-radius;
            if(edge<=0) continue;
            // Leave the controls, the close button and the character's eyes clear.
            double sheet=max(max(30-x,x-769),max(69-y,y-601))-radius;
            double close=hypot(x-1013,y-45)-radius-23;
            double face=hypot(x-910,(y-113)*1.15)-radius-37;
            double clearance=min(min(edge,sheet),min(close,face));
            if(clearance<=0) continue;
            if((x<24 || x>Hub.WIDTH-24) && (y<24 || y>Hub.HEIGHT-24)
                && hypot(min(x,Hub.WIDTH-x)-24,min(y,Hub.HEIGHT-y)-24)>24-radius) continue;
            double opacity=(.81+.15*sin(phase*.71))*min(1,clearance/16);
            int level=(int)round(opacity*(LEVELS-1));
            if(level>0) renderer.draw((float)(x-radius),(float)(y-radius),f.size,f.layer,level);
        }
    }

    /** All opacity steps share a single texture, uploaded once per open screen. */
    public static BufferedImage atlas() {
        BufferedImage image=new BufferedImage(TILE*LEVELS,TILE*LAYERS,BufferedImage.TYPE_INT_ARGB);
        for(int y=0;y<TILE;y++) for(int x=0;x<TILE;x++) {
            double r=hypot(x+.5-TILE*.5,y+.5-TILE*.5)/(TILE*.5);
            for(int layer=0;layer<LAYERS;layer++) {
                double strength=switch(layer) {
                    case 0 -> .89*exp(-6*r*r);
                    case 1 -> .84*exp(-18*r*r)+.22*exp(-4*r*r);
                    default -> .62*exp(-5*r*r);
                };
                for(int level=0;level<LEVELS;level++) {
                    int a=(int)round(255*min(1,strength)*level/(LEVELS-1));
                    image.setRGB(level*TILE+x,layer*TILE+y,(a<<24)|0xF4FAFF);
                }
            }
        }
        return image;
    }
}
