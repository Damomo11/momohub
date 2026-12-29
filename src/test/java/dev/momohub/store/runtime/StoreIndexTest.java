package dev.momohub.store.runtime;

import java.util.*;
import java.nio.file.Path;
import dev.momohub.TestItems;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.*;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class StoreIndexTest {
    @BeforeAll static void loadItems() {
        TestItems.registries();
    }

    @Test void completedScanReplacesAllPreviousRangesAndSurvivesReload(@TempDir Path dir) {
        var cache=new StoreCache(dir,"rescan",TestItems.registries());
        cache.barrels.putAll(cache.loading.join());
        var near=new BlockPos(1,0,0);
        var far=new BlockPos(80,0,0);
        var other=new BlockPos(300,0,0);
        var stone=new Stock(new ItemStack(Items.STONE));
        cache.update(near,1,List.of(new ItemStack(Items.STONE,2)));
        cache.update(far,1,List.of(new ItemStack(Items.STONE,32)));
        cache.update(other,2,List.of(new ItemStack(Items.STONE,5)));

        var scan=cache.new Scan(1);
        assertEquals(0,scan.index.size);
        scan.record(near,List.of(new ItemStack(Items.STONE,7)));
        assertEquals(34,cache.index(1).loose.get(stone));
        assertEquals(5,cache.index(2).loose.get(stone));
        scan.commit();
        assertEquals(1,cache.index(1).size);
        assertEquals(7,cache.index(1).loose.get(stone));
        assertEquals(27*64-7,cache.index(1).capacity(stone));
        assertFalse(cache.barrels.containsKey(far));
        assertEquals(0,cache.index(2).size);
        cache.save();

        var loaded=new StoreCache(dir,"rescan",TestItems.registries());
        loaded.barrels.putAll(loaded.loading.join());
        assertEquals(Set.of(near),loaded.barrels.keySet());
        assertEquals(7,loaded.index(1).loose.get(stone));
        var disjoint=loaded.new Scan(3);
        disjoint.record(other,List.of());
        disjoint.commit();
        assertEquals(Set.of(other),loaded.barrels.keySet());
        assertEquals(0,loaded.index(1).size);
        var empty=loaded.new Scan(3);
        empty.commit();
        assertEquals(0,loaded.index(3).size);
        assertTrue(loaded.barrels.isEmpty());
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
