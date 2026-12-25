package dev.momohub.assist;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** Offsets from the center of the bottom layer, in construction order. */
public final class BeaconPlan {
    public record Cell(int x,int y,int z) {}
    public enum Material { IRON, EMERALD, NONE }
    public static final int LEVELS=4;
    public static final Cell TOP=new Cell(0,LEVELS,0);
    public static final List<Cell> BASE=base();

    private static List<Cell> base() {
        var cells=new ArrayList<Cell>();
        for(int y=0;y<LEVELS;y++) {
            int r=LEVELS-y;
            for(int x=-r;x<=r;x++) for(int z=-r;z<=r;z++) cells.add(new Cell(x,y,z));
        }
        return List.copyOf(cells);
    }

    public record Remaining(int count,List<Cell> layer) {
        public Material choose(int iron,int emerald,boolean creative,Material preferred) {
            if(count==0) return Material.NONE;
            int needed=creative?1:count;
            if(preferred==Material.EMERALD && emerald>=needed) return Material.EMERALD;
            if(iron>=needed) return Material.IRON;
            return emerald>=needed?Material.EMERALD:Material.NONE;
        }
    }

    public static Remaining remaining(Predicate<Cell> built) {
        var layer=new ArrayList<Cell>();
        int count=0;
        for(var cell:BASE) {
            if(built.test(cell)) continue;
            count++;
            if(layer.isEmpty() || layer.getFirst().y==cell.y) layer.add(cell);
        }
        if(count==0) layer.add(TOP);
        return new Remaining(count,List.copyOf(layer));
    }
}
