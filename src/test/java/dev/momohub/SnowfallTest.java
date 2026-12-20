package dev.momohub;

import dev.momohub.ui.Hub;
import dev.momohub.ui.Snowfall;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SnowfallTest {
    private record Point(float x,float y) {}
    private List<Point> positions(double time) {
        var points=new ArrayList<Point>();
        Snowfall.frame(time,(x,y,size,layer,level)->{
            assertTrue(x>=0 && y>=0 && x+size<=Hub.WIDTH && y+size<=Hub.HEIGHT);
            assertTrue(x+size<=30 || x>=769 || y+size<=69 || y>=601);
            assertTrue(layer>=0 && layer<Snowfall.LAYERS && level>0 && level<Snowfall.LEVELS);
            points.add(new Point(x,y));
        });
        return points;
    }
    @Test void snowMovesWithinFrameAndAvoidsControls() {
        var initial=positions(0);
        assertFalse(initial.isEmpty());
        assertNotEquals(initial,positions(.5));
        assertEquals(initial,positions(0));
        for(int i=1;i<=60;i++) assertFalse(positions(i*3.45).isEmpty());
    }
    @Test void atlasTilesFadeFromTransparentToBright() {
        var atlas=Snowfall.atlas();
        int t=Snowfall.TILE;
        assertEquals(Snowfall.LEVELS*t,atlas.getWidth());
        assertEquals(Snowfall.LAYERS*t,atlas.getHeight());
        for(int y=t/2;y<atlas.getHeight();y+=t) {
            int alpha=atlas.getRGB(t/2,y)>>>24;
            assertEquals(0,alpha);
            for(int x=t+t/2;x<atlas.getWidth();x+=t) {
                int next=atlas.getRGB(x,y)>>>24;
                assertTrue(next>alpha);
                alpha=next;
            }
        }
    }
}
