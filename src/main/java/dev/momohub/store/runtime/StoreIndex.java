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
    private static void location(Map<Stock,Set<BlockPos>> positions,Stock key,BlockPos pos,int sign) {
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
        for(var s:stacks) {
            var key=new Stock(s);
            int n=sign*s.getCount();
            add(loose,key,n);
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
    int capacity(Stock key) { return empty*key.sample().getMaxStackSize()+partial.getOrDefault(key,0); }
    Set<Stock> inside(Stock key) {
        var c=boxes.get(key);
        return c==null?Set.of():c.counts.keySet();
    }
    Set<BlockPos> positions(Stock key,boolean whole) {
        return (whole?fullAt:packedAt).getOrDefault(key,Set.of());
    }
}
