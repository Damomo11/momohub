package dev.momohub.vault;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CancellationException;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class VaultRouteTest {
    private static VaultKey key(int x,int y,int z) {
        return new VaultKey("s","d",x,y,z);
    }

    @Test void fixedSnapshotVisitsOnlyOriginalStopsAndCanStartBeyondNearest() {
        var a=key(0,-2,0);
        var b=key(0,1,0);
        var c=key(0,9,0);
        var candidates=new ArrayList<>(List.of(b,c,a));
        var snapshot=new VaultRoute(candidates,.5,.5,.5);
        candidates.clear();
        candidates.add(key(2,3,4));
        var order=snapshot.calculate();
        assertEquals(List.of(a,b,c),order);
        assertEquals(List.of(a,c),VaultRoute.without(order,b));
        assertEquals(List.of(b,c),VaultRoute.without(order,a));
        assertEquals(order,VaultRoute.without(order,candidates.getFirst()));
        assertEquals(List.of(),VaultRoute.without(List.of(a),a));
    }

    @Test void horizontalRadiusIncludesEveryDirectionAndIgnoresElevation() {
        double x=100.5,z=-200.5;
        assertTrue(VaultGeometry.inHorizontalRange(key(100,250,439),x,z,640));
        assertTrue(VaultGeometry.inHorizontalRange(key(100,-60,-841),x,z,640));
        assertTrue(VaultGeometry.inHorizontalRange(key(484,0,311),x,z,640));
        assertFalse(VaultGeometry.inHorizontalRange(key(484,0,312),x,z,640));
        assertFalse(VaultGeometry.inHorizontalRange(key(741,0,-201),x,z,640));
    }

    @Test void routeLengthMatchesAllPermutationsInThreeDimensions() {
        var stops=List.of(key(4,3,7),key(-2,4,3),key(6,5,0),key(9,-7,4),key(-4,5,1),key(7,1,2));
        var origin=key(1,2,3);
        var order=new VaultRoute(stops,1.5,2.5,3.5).calculate();
        assertEquals(new HashSet<>(stops),new HashSet<>(order));
        double length=0;
        var prev=origin;
        for(var stop:order) {
            length+=distance(prev,stop);
            prev=stop;
        }
        assertEquals(shortest(origin,stops),length,1e-8);
    }

    private static double shortest(VaultKey origin,List<VaultKey> stops) {
        return stops.stream().mapToDouble(k->distance(origin,k)+shortest(k,VaultRoute.without(stops,k)))
            .min().orElse(0);
    }

    private static double distance(VaultKey a,VaultKey b) {
        return Math.hypot(Math.hypot(a.x()-b.x(),a.y()-b.y()),a.z()-b.z());
    }

    @Test void emptySingleAndDenseScreensKeepEveryStopOnce() {
        for(int n:new int[]{0,1,19,32}) {
            var stops=IntStream.range(0,n).mapToObj(i->key(i,0,0)).toList();
            assertEquals(stops,new VaultRoute(stops.reversed(),-.5,.5,.5).calculate());
        }
    }

    @Test void exactRouteCoversShuffledGridsAtAndBeyond128() {
        for(int n:new int[]{128,144}) {
            var stops=new ArrayList<VaultKey>();
            for(int i=0;i<n;i++) stops.add(key(i/16,0,i%16));
            Collections.shuffle(stops,new Random(37));
            var route=new VaultRoute(stops,.5,.5,-.5);
            var order=route.calculate(preview->{
                assertEquals(n,preview.size());
                assertEquals(new HashSet<>(stops),new HashSet<>(preview));
            });
            assertEquals(n,order.size());
            assertEquals(new HashSet<>(stops),new HashSet<>(order));
            // Every step must be at least one block, so n blocks certifies optimality.
            var prev=key(0,0,-1);
            for(var stop:order) {
                assertEquals(1,distance(prev,stop),1e-10);
                prev=stop;
            }
            var remaining=new ArrayList<>(order);
            var clicked=remaining.remove(64);
            assertEquals(remaining,VaultRoute.without(order,clicked));
        }
    }

    @Test void pendingSearchCanBeStoppedAfterTheFullPreview() {
        var random=new Random(37);
        var stops=IntStream.range(0,128).mapToObj(i->key(i,random.nextInt(30),random.nextInt(500))).toList();
        var route=new VaultRoute(stops,.5,.5,-.5);
        try {
            assertThrows(CancellationException.class,()->route.calculate(preview->{
                assertEquals(stops.size(),preview.size());
                assertEquals(new HashSet<>(stops),new HashSet<>(preview));
                Thread.currentThread().interrupt();
            }));
        } finally {
            Thread.interrupted();
        }
    }
}
