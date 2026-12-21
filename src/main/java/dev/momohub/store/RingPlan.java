package dev.momohub.store;

import java.util.*;

/** Vertical cross section. Coordinates are relative to the cell containing the player's eyes. */
public final class RingPlan {
    public record Cell(int u,int v) {}
    public static double nearest(Cell cell,double x,double y) {
        return Math.hypot(Math.max(0,Math.abs(cell.u+.5-x)-.499),
                          Math.max(0,Math.abs(cell.v+.5-y)-.499));
    }
    public static List<Cell> ring(double range,double x,double y) {
        var edge=new ArrayList<Cell>();
        var disk=new HashSet<Cell>();
        int max=(int)Math.ceil(range)+1;
        for(int u=-max;u<=max;u++) for(int v=-max;v<=max;v++) {
            Cell point=new Cell(u,v);
            if(nearest(point,x,y)>range) continue;
            int du=u+.5>=x?1:-1,dv=v+.5>=y?1:-1;
            // A lone tip cannot belong to a closed face-connected loop.
            if(nearest(new Cell(u-du,v),x,y)>range || nearest(new Cell(u,v-dv),x,y)>range) continue;
            disk.add(point);
        }
        for(Cell point:disk) {
            int u=point.u,v=point.v;
            if(!disk.contains(new Cell(u+1,v)) || !disk.contains(new Cell(u-1,v))
                || !disk.contains(new Cell(u,v+1)) || !disk.contains(new Cell(u,v-1))) edge.add(point);
        }
        edge.sort(Comparator.comparingDouble(c->Math.atan2(c.v+.5-y,c.u+.5-x)));
        var loop=new LinkedHashSet<Cell>();
        for(int i=0;i<edge.size();i++) {
            Cell a=edge.get(i),b=edge.get((i+1)%edge.size());
            loop.add(a);
            if(a.u!=b.u && a.v!=b.v) {
                Cell p=new Cell(a.u,b.v),q=new Cell(b.u,a.v);
                loop.add(disk.contains(p)?p:q);
            }
        }
        return List.copyOf(loop);
    }
}
