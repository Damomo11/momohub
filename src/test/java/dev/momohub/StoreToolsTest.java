package dev.momohub;

import dev.momohub.store.AislePlan;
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
    @Test void compactWarehouseLeavesAnOpenAisle() {
        for(double x:new double[]{.01,.5,.97}) for(double z:new double[]{.01,.5,.97})
            for(double reach:new double[]{2,2.5,4.5,6,8.5,12,64}) {
                var plan=AislePlan.build(reach,x,1.62,z);
                assertFalse(plan.isEmpty());
                assertEquals(0,plan.size()%5);
                var cells=new HashSet<>(plan);
                assertEquals(plan.size(),cells.size());
                for(int slice=0;slice<plan.size()/5;slice++) {
                    assertFalse(cells.contains(new AislePlan.Cell(0,0,slice)));
                    assertFalse(cells.contains(new AislePlan.Cell(0,1,slice)));
                    assertTrue(cells.contains(new AislePlan.Cell(0,2,slice)));
                    for(int side:new int[]{-1,1}) for(int y=0;y<2;y++)
                        assertTrue(cells.contains(new AislePlan.Cell(side,y,slice)));
                }
                for(var cell:plan) {
                    double dx=x-Math.clamp(x,cell.across()+.001,cell.across()+.999);
                    double dy=1.62-Math.clamp(1.62,cell.up()+.001,cell.up()+.999);
                    double dz=z-Math.clamp(z,cell.forward()+.001,cell.forward()+.999);
                    assertTrue(dx*dx+dy*dy+dz*dz<=reach*reach);
                }
            }
    }
}
