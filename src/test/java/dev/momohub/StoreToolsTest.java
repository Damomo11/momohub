package dev.momohub;

import dev.momohub.store.RingPlan;
import dev.momohub.store.StoreSearch;
import dev.momohub.store.StoreAmount;
import java.util.HashSet;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StoreToolsTest {
    @Test void wholeBoxesAreSeparateFromLooseSpace() {
        var glass=new StoreAmount(1664,1728,27,1728,2,32344105);
        assertEquals(1,glass.whole(1728));
        assertEquals(2,glass.whole(3456));
        assertFalse(glass.allowed(1727));
        assertTrue(glass.allowed(1729));
        assertEquals(1,glass.whole(1729));
        assertEquals(2,glass.whole(3457));
        assertTrue(glass.allowed(3457));
        assertEquals(1729,glass.step(1728,1));
        assertFalse(new StoreAmount(2,1728,1,64,2,1730).allowed(1729));
        assertTrue(new StoreAmount(2,1728,1,65,2,1730).allowed(1729));
        assertEquals(1730,new StoreAmount(2,1728,1,128,2,1730).maximum());
        assertFalse(new StoreAmount(64,1728,1,128,0,3000).allowed(1729));
        assertEquals(1728,glass.step(1664,1));
        assertEquals(1664,glass.step(1728,-1));
        assertEquals(0,glass.whole(1664));
        assertFalse(glass.allowed(28*1728));
        var singleSlot=new StoreAmount(0,432,1);
        assertTrue(singleSlot.allowed(432));
        assertEquals(432,singleSlot.step(432,-1));
        assertFalse(singleSlot.allowed(16));
        assertFalse(StoreAmount.NONE.allowed(1));
        assertEquals(0,new StoreAmount(2000,1728,0).whole(1728));
    }
    @Test void pinyin() {
        var name=StoreSearch.index("苔石砖 · 圆石");
        assertTrue(name.contains("圆石"));
        assertTrue(name.contains("yuanshi"));
        assertTrue(name.contains("ys"));
        assertTrue(StoreSearch.index("钻石镐").contains("zsg"));
    }
    @Test void ringFitsAndCloses() {
        for(double x:new double[]{.01,.25,.5,.97}) for(double y:new double[]{.06,.5,.62,.99})
            for(double reach:new double[]{2,2.5,4.5,5,6,8.5,12,32,64}) {
                var loop=RingPlan.ring(reach,x,y);
                assertTrue(loop.size()>=8);
                assertEquals(loop.size(),new HashSet<>(loop).size());
                for(int i=0;i<loop.size();i++) {
                    var a=loop.get(i);
                    var b=loop.get((i+1)%loop.size());
                    assertTrue(RingPlan.nearest(a,x,y)<=reach);
                    assertEquals(1,Math.abs(a.u()-b.u())+Math.abs(a.v()-b.v()),()->"Gap: "+a+" "+b+" at "+x+" "+y+" "+reach);
                }
            }
    }
}
