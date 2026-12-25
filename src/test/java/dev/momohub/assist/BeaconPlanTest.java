package dev.momohub.assist;

import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import static dev.momohub.assist.BeaconPlan.*;
import static dev.momohub.assist.BeaconPlan.Material.*;
import static org.junit.jupiter.api.Assertions.*;

class BeaconPlanTest {
    @Test void layersMustFinishBeforeTheNextOne() {
        var built=new HashSet<Cell>();
        int total=164;
        for(int y=0;y<4;y++) {
            int radius=4-y;
            var plan=remaining(built::contains);
            assertEquals(total,plan.count());
            assertEquals((2*radius+1)*(2*radius+1),plan.layer().size());
            for(var cell:plan.layer()) {
                assertEquals(y,cell.y());
                assertTrue(Math.abs(cell.x())<=radius && Math.abs(cell.z())<=radius);
                assertTrue(built.add(cell));
                total--;
            }
        }
        assertEquals(new Remaining(0,List.of(new Cell(0,4,0))),remaining(built::contains));
        var hole=new Cell(-4,0,3);
        built.remove(hole);
        assertEquals(new Remaining(1,List.of(hole)),remaining(built::contains));
    }

    @Test void oneMaterialMustCoverAllMissingBlocks() {
        var plan=remaining(c->false);
        assertEquals(NONE,plan.choose(100,100,false,NONE));
        assertEquals(IRON,plan.choose(164,164,false,NONE));
        assertEquals(EMERALD,plan.choose(163,164,false,NONE));
        assertEquals(EMERALD,plan.choose(164,164,false,EMERALD));
        assertEquals(IRON,plan.choose(1,0,true,NONE));
        assertEquals(NONE,plan.choose(0,0,true,NONE));
        assertEquals(EMERALD,remaining(c->c.y()<3).choose(8,9,false,NONE));
    }
}
