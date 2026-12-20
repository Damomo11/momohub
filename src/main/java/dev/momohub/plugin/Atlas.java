package dev.momohub.plugin;

import com.google.gson.Gson;
import java.util.*;
import java.io.*;
import java.nio.file.Path;
import java.util.zip.ZipFile;
import java.nio.charset.StandardCharsets;

/** A data-only extension. No downloaded class is ever loaded. */
public final class Atlas {
    public record Group(String dimension,String name,String key,boolean biome,int count) {}
    public record PortalRule(String enchantmentName) {}
    public record Definition(int schema,String id,String name,String version,List<Group> groups,String tradeEntity,
                             PortalRule portalCleanup) {
        public Definition(int schema,String id,String name,String version,List<Group> groups,String tradeEntity) {
            this(schema,id,name,version,groups,tradeEntity,null);
        }
    }
    public record Point(String key,String name,int x,int y,int z,int region) {
        public double distance(double px,double pz) { return Math.hypot(x-px,z-pz); }
        public String coords() { return x+"   "+(region<0?y+"   ":"")+z; }
        public String token() { return key+"@"+(region<0?x+","+y+","+z:"r"+region); }
        public boolean reached(double px,double pz) {
            return region<0 ? distance(px,pz)<=16 : Math.floor(px/64)==Math.floor(x/64.0) && Math.floor(pz/64)==Math.floor(z/64.0);
        }
    }
    private static final String RESOURCE="[a-z0-9_.-]+:[a-z0-9_./-]+";
    public static Definition read(Path file) throws IOException {
        try(var zip=new ZipFile(file.toFile())) {
            var entry=zip.getEntry("plugin.json");
            if(entry==null || entry.getSize()>262144) throw new IOException();
            var d=new Gson().fromJson(new String(zip.getInputStream(entry).readNBytes(262145),StandardCharsets.UTF_8),Definition.class);
            if(d.schema()!=1 || !d.id().matches("[a-z][a-z0-9-]{0,47}") || d.name().length()>48 ||
                !d.version().matches("[0-9.]{1,24}") || d.groups().size()>1000 ||
                (d.groups().isEmpty() && d.tradeEntity()==null && d.portalCleanup()==null) ||
                (d.portalCleanup()!=null && (!d.groups().isEmpty() || d.tradeEntity()!=null ||
                    d.portalCleanup().enchantmentName()==null || d.portalCleanup().enchantmentName().isBlank() ||
                    d.portalCleanup().enchantmentName().length()>32)) ||
                (d.tradeEntity()!=null && !d.tradeEntity().matches(RESOURCE))) throw new IOException();
            long total=0;
            for(int i=0;i<d.groups().size();i++) {
                var g=d.groups().get(i);
                var e=zip.getEntry(""+i);
                if(!g.dimension().matches(RESOURCE) || !g.key().matches(RESOURCE) || g.name().length()>64 ||
                    g.count()<=0 || g.count()>1000000 || (total+=g.count())>10000000 ||
                    e==null || e.getSize()!=10L*g.count()) throw new IOException();
            }
            return d;
        }
    }

    // Each sorted X column stores either a structure or a run of 64-block biome cells.
    // Keep only one type in memory and visit columns in order of increasing X distance.
    public static final class Index {
        final Group group;
        final int[] x,y,z,region;
        public Index(Path file,int index,Group group) throws IOException {
            this.group=group;
            int n=group.count();
            x=new int[n]; y=new int[n]; z=new int[n]; region=new int[n];
            try(var zip=new ZipFile(file.toFile());
                var in=new DataInputStream(new BufferedInputStream(zip.getInputStream(zip.getEntry(""+index))))) {
                for(int i=0;i<n;i++) {
                    if(group.biome()) {
                        x[i]=in.readShort()*64+32; y[i]=in.readShort(); z[i]=in.readShort(); region[i]=in.readInt();
                        if(region[i]<0 || region[i]>=n || y[i]>z[i]) throw new IOException();
                    } else {
                        x[i]=in.readInt(); y[i]=in.readShort(); z[i]=in.readInt(); region[i]=-1;
                    }
                    if(i>0 && x[i]<x[i-1]) throw new IOException();
                }
            }
        }
        public List<Point> nearest(double px,double pz,Set<String> visited,int limit) {
            int right=Arrays.binarySearch(x,(int)Math.floor(px));
            if(right<0) right=~right;
            int left=right-1;
            var best=new TreeMap<Double,LinkedHashSet<Point>>();
            var byKey=new HashMap<String,Point>();
            while(left>=0 || right<x.length) {
                int i=right==x.length || left>=0 && px-x[left]<x[right]-px ? left-- : right++;
                double cutoff=byKey.size()<limit?Double.POSITIVE_INFINITY:best.lastKey();
                if(Math.abs(px-x[i])>cutoff) break;
                int tz=group.biome()?Math.clamp((int)Math.floor(pz/64),y[i],z[i])*64+32:z[i];
                double dx=px-x[i],dz=pz-tz;
                if(dx*dx+dz*dz>=cutoff*cutoff) continue;
                double distance=Math.hypot(dx,dz);
                if(distance>=cutoff) continue;
                var p=new Point(group.key(),group.name(),x[i],group.biome()?0:y[i],tz,region[i]);
                String key=p.token();
                if(visited.contains(key) || p.reached(px,pz)) continue;
                Point prior=byKey.get(key);
                if(prior!=null) {
                    double old=prior.distance(px,pz);
                    if(old<=distance) continue;
                    var set=best.get(old);
                    set.remove(prior);
                    if(set.isEmpty()) best.remove(old);
                }
                best.computeIfAbsent(distance,k->new LinkedHashSet<>()).add(p);
                byKey.put(key,p);
                if(byKey.size()>limit) {
                    var bucket=best.lastEntry().getValue();
                    byKey.remove(bucket.removeLast().token());
                    if(bucket.isEmpty()) best.pollLastEntry();
                }
            }
            return best.values().stream().flatMap(Set::stream).toList();
        }
    }

    public static final int MAX_STOPS=256, EXACT=12;

    // Larger itineraries use a nearest-neighbor seed and bounded open-path 2-opt.
    private static List<Point> optimize(List<Point> points,double x,double z,Point first) {
        var path=new ArrayList<>(points);
        int n=path.size();
        Point origin=new Point("","",(int)x,0,(int)z,-1);
        for(int i=0;i<n;i++) {
            Point from=i==0?origin:path.get(i-1);
            int best=i;
            if(i==0 && first!=null) best=path.indexOf(first);
            else for(int j=i+1;j<n;j++)
                if(path.get(j).distance(from.x,from.z)<path.get(best).distance(from.x,from.z)) best=j;
            Collections.swap(path,i,best);
        }
        for(int pass=0;pass<6;pass++) {
            boolean changed=false;
            for(int i=first==null?0:1;i<n-1;i++) {
                Point a=i==0?origin:path.get(i-1);
                for(int j=i+1;j<n;j++) {
                    Point b=path.get(i), c=path.get(j);
                    double gain=b.distance(a.x,a.z)-c.distance(a.x,a.z);
                    if(j+1<n) {
                        Point d=path.get(j+1);
                        gain+=d.distance(c.x,c.z)-d.distance(b.x,b.z);
                    }
                    if(gain>0.001) { Collections.reverse(path.subList(i,j+1));changed=true; }
                }
            }
            if(!changed) break;
        }
        return List.copyOf(path);
    }

    /** Open travelling-salesman path from the player, with an optional fixed first stop. */
    public static List<Point> route(List<Point> points,double x,double z,Point first) {
        int n=points.size();
        if(n>MAX_STOPS || first!=null && !points.contains(first)) throw new IllegalArgumentException();
        if(n>EXACT) return optimize(points,x,z,first);
        if(n<2) return List.copyOf(points);
        int end=(1<<n)-1;
        double[] cost=new double[(end+1)*n], distances=new double[n*n];
        int[] prev=new int[cost.length];
        Arrays.fill(cost,Double.POSITIVE_INFINITY);
        for(int i=0;i<n;i++) {
            var p=points.get(i);
            if(first==null || first.equals(p)) cost[(1<<i)*n+i]=p.distance(x,z);
            for(int j=0;j<n;j++) distances[i*n+j]=points.get(j).distance(p.x,p.z);
        }
        for(int mask=1;mask<end;mask++) for(int i=0;i<n;i++) {
            double base=cost[mask*n+i];
            if(!Double.isFinite(base)) continue;
            for(int bits=end^mask;bits!=0;bits&=bits-1) {
                int j=Integer.numberOfTrailingZeros(bits), idx=(mask|1<<j)*n+j;
                double next=base+distances[i*n+j];
                if(next<cost[idx]) { cost[idx]=next; prev[idx]=i; }
            }
        }
        int last=0;
        for(int i=1;i<n;i++) if(cost[end*n+i]<cost[end*n+last]) last=i;
        var result=new ArrayList<Point>();
        while(end!=0) {
            result.add(points.get(last));
            int before=prev[end*n+last];
            end^=1<<last;
            last=before;
        }
        Collections.reverse(result);
        return List.copyOf(result);
    }
}