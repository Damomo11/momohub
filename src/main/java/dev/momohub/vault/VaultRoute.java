package dev.momohub.vault;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/** One open tour from a fixed player position, measured in 3D blocks. */
public final class VaultRoute {
    private final List<VaultKey> stops;
    private final double x,y,z;

    public VaultRoute(List<VaultKey> stops,double x,double y,double z) {
        // Resolve equal-distance ties consistently across scans.
        this.stops=stops.stream().sorted(Comparator.comparingInt(VaultKey::x)
            .thenComparingInt(VaultKey::y).thenComparingInt(VaultKey::z)).toList();
        this.x=x;
        this.y=y;
        this.z=z;
    }

    public static List<VaultKey> without(List<VaultKey> order,VaultKey clicked) {
        return order.stream().filter(key->!key.equals(clicked)).toList();
    }

    public boolean contains(VaultKey key) {
        return stops.contains(key);
    }

    public List<VaultKey> calculate() {
        return calculate(preview->{});
    }

    public List<VaultKey> calculate(Consumer<List<VaultKey>> preview) {
        int n=stops.size();
        if(n<2) return stops;
        // Start at the player (n). A zero-cost endpoint (n+1) lets any vault be last.
        double[][] distance=new double[n+2][n+2];
        for(int i=0;i<=n;i++) {
            for(int j=0;j<i;j++)
                distance[j][i]=distance[i][j]=distance(i==n?null:stops.get(i),stops.get(j));
        }
        var search=new VaultPathSearch(distance);
        preview.accept(keys(search.initialPath()));
        return keys(search.solve());
    }

    private List<VaultKey> keys(int[] path) {
        return Arrays.stream(path).mapToObj(stops::get).toList();
    }

    private double distance(VaultKey a,VaultKey b) {
        double dx=b.x()+.5-(a==null?x:a.x()+.5);
        double dy=b.y()+.5-(a==null?y:a.y()+.5);
        double dz=b.z()+.5-(a==null?z:a.z()+.5);
        return Math.sqrt(dx*dx+dy*dy+dz*dz);
    }

}
