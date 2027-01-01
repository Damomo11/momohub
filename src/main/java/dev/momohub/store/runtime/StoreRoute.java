package dev.momohub.store.runtime;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Each stop is a cross-section of a horizontal aisle, including its walls and roof. */
final class StoreRoute {
    private final boolean eastWest;
    private final NavigableSet<Integer> centers=new TreeSet<>();
    private final Set<Integer> narrow=new HashSet<>();

    StoreRoute(Collection<BlockPos> barrels,BlockPos origin,Direction facing) {
        this(barrels,origin,facing,0);
    }

    StoreRoute(Collection<BlockPos> barrels,BlockPos origin,Direction facing,int axis) {
        // End caps and decorative gaps make barrel facing unreliable. Compare continuous
        // runs in both directions, using the player's two-block opening to find aisles.
        var grid=barrels instanceof Set<?> ? barrels : new HashSet<>(barrels);
        int xLinks=0,zLinks=0;
        var xs=new TreeMap<Integer,Integer>();
        var zs=new TreeMap<Integer,Integer>();
        for(var p:grid) {
            if(grid.contains(p.east())) xLinks++;
            if(grid.contains(p.south())) zLinks++;
            if(p.getY()==origin.getY() || p.getY()==origin.getY()+1) {
                xs.merge(p.getX(),1,Integer::sum);
                zs.merge(p.getZ(),1,Integer::sum);
            }
        }
        var xGaps=gaps(xs);
        var zGaps=gaps(zs);
        // A short but wide cylinder has more links across the walls than along the aisle.
        // Prefer the opening the player is actually standing in when the two axes disagree.
        boolean inXGap=insideGap(xs,origin.getX());
        boolean inZGap=insideGap(zs,origin.getZ());
        eastWest=switch(axis) {
            case 1 -> true;
            case 2 -> false;
            default -> inXGap!=inZGap?inZGap:xLinks==zLinks?facing.getAxis()==Direction.Axis.X:xLinks>zLinks;
        };
        centers.addAll(eastWest?zGaps:xGaps);
        var walls=eastWest?zs:xs;
        for(int center:centers) {
            int cell=center/2;
            if(center%2==0 && walls.containsKey(cell-1) && walls.containsKey(cell+1)) narrow.add(center);
        }
        if(axis!=0 && centers.isEmpty()) {
            int center=2*across(origin);
            centers.add(center);
            narrow.add(center);
        }
    }

    private static boolean insideGap(NavigableMap<Integer,Integer> counts,int coordinate) {
        return !counts.containsKey(coordinate) && counts.lowerKey(coordinate)!=null && counts.higherKey(coordinate)!=null;
    }

    private static List<Integer> gaps(NavigableMap<Integer,Integer> counts) {
        // Ignore isolated barrels sticking into an otherwise open aisle.
        int max=counts.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        counts.values().removeIf(n->n*3<max);
        var gaps=new ArrayList<Integer>();
        Integer previous=null;
        for(int column:counts.keySet()) {
            // Twice the center coordinate keeps even-width aisles exact.
            if(previous!=null && column-previous>1) gaps.add(previous+column);
            previous=column;
        }
        return gaps;
    }

    private int along(BlockPos p) { return eastWest?p.getX():p.getZ(); }
    private int across(BlockPos p) { return eastWest?p.getZ():p.getX(); }

    private int aisle(BlockPos p) {
        if(centers.isEmpty()) return 0;
        int coordinate=2*across(p);
        Integer lo=centers.floor(coordinate), hi=centers.ceiling(coordinate);
        return lo==null || hi!=null && hi-coordinate<coordinate-lo?hi:lo;
    }

    boolean sameAisle(BlockPos feet,BlockPos barrel) {
        int center=aisle(barrel);
        if(narrow.contains(center)) return across(feet)==center/2;
        return !centers.isEmpty() && aisle(feet)==center;
    }

    // A wide or unrecognized opening may have several valid standing cells.
    BlockPos station(BlockPos barrel,int floorY) {
        int center=aisle(barrel);
        if(!narrow.contains(center)) return null;
        return eastWest?new BlockPos(barrel.getX(),floorY,center/2):new BlockPos(center/2,floorY,barrel.getZ());
    }

    void orderPickup(Deque<BlockPos> pending,BlockPos origin,java.util.function.Predicate<BlockPos> inReach) {
        if(pending.size()<2) return;
        var near=new ArrayList<BlockPos>();
        pending.removeIf(p->{
            if(!inReach.test(p)) return false;
            near.add(p);
            return true;
        });
        var nearest=Comparator.<BlockPos>comparingDouble(origin::distSqr).thenComparingLong(BlockPos::asLong);
        if(centers.isEmpty()) {
            var sorted=new ArrayList<>(pending);
            sorted.sort(nearest);
            pending.clear();
            pending.addAll(sorted);
        } else order(pending,origin,true);
        near.sort(nearest.reversed());
        near.forEach(pending::addFirst);
    }

    void order(Deque<BlockPos> pending,BlockPos origin) {
        order(pending,origin,false);
    }

    private void order(Deque<BlockPos> pending,BlockPos origin,boolean pickup) {
        if(pending.size()<2) return;
        var lanes=new TreeMap<Integer,List<BlockPos>>(Comparator
            .comparingInt((Integer c)->Math.abs(c-2*across(origin))).thenComparingInt(c->c));
        for(var p:pending) lanes.computeIfAbsent(aisle(p),k->new ArrayList<>()).add(p);
        pending.clear();
        int start=along(origin);
        for(var lane:lanes.values()) {
            var limits=lane.stream().mapToInt(this::along).summaryStatistics();
            // From the middle visit the shorter arm first, then sweep to the far end.
            int from=start;
            int first=start-limits.getMin()<=limits.getMax()-start?-1:1;
            if(pickup) {
                // Most withdrawals finish at the first stocked section.
                int nearest=0;
                for(var pos:lane) {
                    int delta=along(pos)-from;
                    if(delta!=0 && (nearest==0 || Math.abs(delta)<Math.abs(nearest)
                        || Math.abs(delta)==Math.abs(nearest) && delta<nearest)) nearest=delta;
                }
                if(nearest!=0) first=Integer.signum(nearest);
            }
            int sign=first;
            lane.sort(Comparator.<BlockPos>comparingInt(p->sign*(along(p)-from)>=0?0:1)
                .thenComparingInt(p->Math.abs(along(p)-from))
                .thenComparingDouble(p->-p.distSqr(origin))
                .thenComparingLong(BlockPos::asLong));
            pending.addAll(lane);
            start=along(lane.getLast());
        }
    }
}
