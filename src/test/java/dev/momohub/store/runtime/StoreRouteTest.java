package dev.momohub.store.runtime;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StoreRouteTest {
    private static List<BlockPos> cylinder(boolean eastWest,int min,int max) {
        var result=new ArrayList<BlockPos>();
        for(int i=min;i<=max;i++) for(int side=-4;side<=4;side++) for(int up=-3;up<=5;up++) {
            if(side==0 && up>=-1 && up<=1 || side*side+(up-1)*(up-1)>16) continue;
            result.add(eastWest?new BlockPos(i,up,side):new BlockPos(side,up,i));
        }
        Collections.shuffle(result,new Random(21));
        return result;
    }

    @Test void bothAxesFinishEachSliceAndVisitShorterArmFirst() {
        for(boolean eastWest:new boolean[]{true,false}) {
            var all=cylinder(eastWest,-2,9);
            var route=new StoreRoute(all,BlockPos.ZERO,eastWest?Direction.NORTH:Direction.WEST);
            var pending=new ArrayDeque<>(all);
            route.order(pending,BlockPos.ZERO);
            assertEquals(all.size(),pending.size());
            assertEquals(Set.copyOf(all),Set.copyOf(pending));
            var sections=new ArrayList<Integer>();
            for(var p:pending) {
                assertTrue(route.sameAisle(BlockPos.ZERO,p));
                int n=eastWest?p.getX():p.getZ();
                if(sections.isEmpty() || sections.getLast()!=n) sections.add(n);
            }
            assertEquals(List.of(0,-1,-2,1,2,3,4,5,6,7,8,9),sections);
        }
    }

    @Test void sparseServuxFallbackKeepsOriginalAxisAndSkipsSuccessfulReads() {
        var origin=new BlockPos(14,0,0);
        var route=new StoreRoute(cylinder(true,-10,14),origin,Direction.NORTH);
        var pending=new ArrayDeque<>(List.of(new BlockPos(8,0,4),new BlockPos(9,0,-4),new BlockPos(8,0,-1)));
        route.order(pending,origin);
        assertEquals(List.of(9,8,8),pending.stream().map(BlockPos::getX).toList());
    }

    @Test void backToBackWallsOnlyChangeAislesOnce() {
        var origin=new BlockPos(4,0,0);
        var pending=new ArrayDeque<BlockPos>();
        for(int i=2;i<=6;i++) for(int z:new int[]{-1,1,2,4}) pending.add(new BlockPos(i,1,z));
        var route=new StoreRoute(pending,origin,Direction.SOUTH);
        route.order(pending,origin);
        for(int i=0;i<20;i++) {
            var p=pending.remove();
            assertEquals(i<10,p.getZ()<2);
            assertEquals(i<10,route.sameAisle(origin,p));
        }
    }

    @Test void shortWideRingIsStillAccessibleFromItsCenter() {
        var all=cylinder(false,-1,1);
        var route=new StoreRoute(all,BlockPos.ZERO,Direction.EAST);
        assertTrue(route.sameAisle(BlockPos.ZERO,new BlockPos(-4,1,0)));
    }

    @Test void grazingContactTargetsTheVisibleFaceWithinReach() {
        var eye=new Vec3(.5,1.62,.5);
        var barrel=new BlockPos(4,1,1);
        var point=StoreWalk.surface(eye,barrel,Direction.NORTH);
        assertNotNull(point);
        assertEquals(barrel,BlockPos.containing(point));
        assertTrue(point.distanceTo(eye)<4);
        assertNull(StoreWalk.surface(eye,barrel,Direction.SOUTH));
    }
}
