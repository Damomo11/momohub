package dev.momohub.store.runtime;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

/** Maintained as entire barrels are replaced. Opening either view never walks the barrel grid. */
final class StoreIndex {
    final Map<Stock,Integer> loose=new HashMap<>(), flat=new HashMap<>(), full=new HashMap<>();
    private final Map<Stock,Integer> partial=new HashMap<>();
    private final Map<Stock,Contents> boxes=new HashMap<>();
    private final Map<Stock,Set<BlockPos>> packedAt=new HashMap<>(), fullAt=new HashMap<>();
    private final Map<Stock,Set<BlockPos>> looseAt=new HashMap<>(), partialAt=new HashMap<>();
    // A 16³ bucket only needs opening when it might contain the next nearest empty slot.
    private final Map<BlockPos,Set<BlockPos>> freeBySection=new HashMap<>();
    private int empty;
    int size;
    long revision;

    private record Contents(Map<Stock,Integer> counts,Stock whole) {
        static Contents of(Stock box) {
            var items=Stock.contents(box.sample());
            var counts=new HashMap<Stock,Integer>();
            for(var s:items) add(counts,new Stock(s),s.getCount());
            var one=counts.size()==1?counts.keySet().iterator().next():null;
            return new Contents(counts,one!=null && one.full(items)?one:null);
        }
    }
    private static void add(Map<Stock,Integer> map,Stock key,int change) {
        if(change!=0) map.merge(key,change,(a,b)->a+b==0?null:a+b);
    }
    private static <K> void location(Map<K,Set<BlockPos>> positions,K key,BlockPos pos,int sign) {
        if(sign>0) positions.computeIfAbsent(key,k->new HashSet<>()).add(pos);
        else {
            var set=positions.get(key);
            if(set!=null && set.remove(pos) && set.isEmpty()) positions.remove(key);
        }
    }
    void change(BlockPos pos,List<ItemStack> stacks,int unavailable,int sign) {
        revision++;
        size+=sign;
        empty+=sign*(27-stacks.size()-unavailable);
        if(stacks.size()+unavailable<27) {
            var section=new BlockPos(pos.getX() & ~15,pos.getY() & ~15,pos.getZ() & ~15);
            location(freeBySection,section,pos,sign);
        }
        for(var s:stacks) {
            var key=new Stock(s);
            int n=sign*s.getCount();
            add(loose,key,n);
            location(looseAt,key,pos,sign);
            if(s.getCount()<s.getMaxStackSize()) location(partialAt,key,pos,sign);
            add(partial,key,sign*Math.max(0,s.getMaxStackSize()-s.getCount()));
            if(!Stock.box(s)) { add(flat,key,n); continue; }
            var box=boxes.computeIfAbsent(key,Contents::of);
            for(var e:box.counts.entrySet()) {
                add(flat,e.getKey(),n*e.getValue());
                location(packedAt,e.getKey(),pos,sign);
            }
            if(box.whole!=null) {
                add(full,box.whole,n);
                location(fullAt,box.whole,pos,sign);
            }
            if(!loose.containsKey(key)) boxes.remove(key);
        }
    }
    /** Snapshot matching barrels before clicks replace their entries in the index. */
    Iterator<BlockPos> targets(Stock key,boolean deposit,BlockPos origin) {
        var locations=looseAt.getOrDefault(key,Set.of());
        var nearest=Comparator.<BlockPos>comparingDouble(origin::distSqr).thenComparingLong(BlockPos::asLong);
        if(!deposit) return locations.stream().sorted(nearest).toList().iterator();
        var partials=partialAt.getOrDefault(key,Set.of());
        var existing=new HashSet<BlockPos>();
        for(var pos:locations) {
            var section=new BlockPos(pos.getX() & ~15,pos.getY() & ~15,pos.getZ() & ~15);
            if(partials.contains(pos) || freeBySection.getOrDefault(section,Set.of()).contains(pos)) existing.add(pos);
        }
        return new Iterator<>() {
            private final Iterator<BlockPos> preferred=existing.stream().sorted(nearest).toList().iterator();
            private final PriorityQueue<BlockPos> open=new PriorityQueue<>(nearest);
            private PriorityQueue<BlockPos> sections;

            private double lowerBound(BlockPos min) {
                double dx=Math.clamp(origin.getX()-min.getX(),0,15)+min.getX()-origin.getX();
                double dy=Math.clamp(origin.getY()-min.getY(),0,15)+min.getY()-origin.getY();
                double dz=Math.clamp(origin.getZ()-min.getZ(),0,15)+min.getZ()-origin.getZ();
                return dx*dx+dy*dy+dz*dz;
            }

            @Override public boolean hasNext() {
                if(preferred.hasNext()) return true;
                if(sections==null) {
                    sections=new PriorityQueue<>(Comparator.comparingDouble(this::lowerBound));
                    sections.addAll(freeBySection.keySet());
                }
                while(!sections.isEmpty() && (open.isEmpty() || lowerBound(sections.peek())<=origin.distSqr(open.peek()))) {
                    for(var pos:freeBySection.getOrDefault(sections.remove(),Set.of()))
                        if(!existing.contains(pos)) open.add(pos);
                }
                return !open.isEmpty();
            }

            @Override public BlockPos next() {
                if(preferred.hasNext()) return preferred.next();
                if(!hasNext()) throw new NoSuchElementException();
                return open.remove();
            }
        };
    }

    int capacity(Stock key) { return empty*key.sample().getMaxStackSize()+partial.getOrDefault(key,0); }
    Set<Stock> inside(Stock key) {
        var c=boxes.get(key);
        return c==null?Set.of():c.counts.keySet();
    }
    Set<BlockPos> positions(Stock key,boolean whole) {
        return (whole?fullAt:packedAt).getOrDefault(key,Set.of());
    }
    Set<BlockPos> loosePositions(Stock key) { return looseAt.getOrDefault(key,Set.of()); }
}
