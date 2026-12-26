package dev.momohub.store.runtime;

import java.util.*;
import dev.momohub.TestItems;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.*;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StoreIndexTest {
    @BeforeAll static void loadItems() {
        TestItems.registries();
    }

    @Test void pickupAndDepositIndicesFollowBarrelReplacementAndUnresolvedSlots() {
        var index=new StoreIndex();
        var origin=BlockPos.ZERO;
        var full=List.of(new ItemStack(Items.STONE,64));
        var partial=List.of(new ItemStack(Items.STONE,1),new ItemStack(Items.STONE,4));
        var stone=new Stock(full.getFirst());
        var a=new BlockPos(30,0,0);
        var b=new BlockPos(-1,0,0);
        var c=new BlockPos(5,0,0);
        var d=new BlockPos(-17,0,0);
        index.change(a,partial,25,1);
        index.change(b,full,26,1);
        index.change(c,List.of(),0,1);
        index.change(d,List.of(),0,1);
        assertEquals(123+54*64,index.capacity(stone));
        var pickup=index.targets(stone,false,origin);
        assertEquals(b,pickup.next());
        assertEquals(a,pickup.next());
        assertFalse(pickup.hasNext());
        var put=index.targets(stone,true,origin);
        assertEquals(a,put.next());
        index.change(a,partial,25,-1);
        index.change(a,full,26,1);
        assertEquals(c,put.next());
        assertEquals(d,put.next());
        assertFalse(put.hasNext());
        index.change(c,List.of(),0,-1);
        var changed=index.targets(stone,true,origin);
        assertEquals(d,changed.next());
        assertFalse(changed.hasNext());
    }

    @Test void preferExistingStacksAndVisitAnEmptyBarrelOnlyOnceAcrossSections() {
        var index=new StoreIndex();
        var item=new ItemStack(Items.EMERALD,64);
        var near=new BlockPos(15,0,0);
        var sameSection=new BlockPos(0,0,0);
        var nextSection=new BlockPos(16,0,0);
        var existing=new BlockPos(-60,20,5);
        index.change(sameSection,List.of(),0,1);
        index.change(nextSection,List.of(),0,1);
        index.change(existing,List.of(item),0,1);
        var targets=index.targets(new Stock(item),true,near);
        assertEquals(existing,targets.next());
        assertEquals(nextSection,targets.next());
        assertEquals(sameSection,targets.next());
        assertFalse(targets.hasNext());
    }

    @Test void lazyEmptySlotSearchMatchesFullSortAcrossNegativeCoordinatesAndTies() {
        var index=new StoreIndex();
        var key=new Stock(new ItemStack(Items.STONE));
        var random=new Random(9832);
        var positions=new HashSet<BlockPos>();
        for(int i=0;i<1024;i++) positions.add(new BlockPos(random.nextInt(-96,96),
            random.nextInt(-30,36),random.nextInt(-96,96)));
        for(var p:positions) index.change(p,List.of(),0,1);
        for(var origin:List.of(BlockPos.ZERO,new BlockPos(-16,15,-1),new BlockPos(33,0,73))) {
            var expected=positions.stream().sorted(Comparator.<BlockPos>comparingDouble(origin::distSqr)
                .thenComparingLong(BlockPos::asLong)).toList();
            var actual=new ArrayList<BlockPos>();
            index.targets(key,true,origin).forEachRemaining(actual::add);
            assertEquals(expected,actual);
        }
    }
}
