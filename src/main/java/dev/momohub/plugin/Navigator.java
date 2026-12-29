package dev.momohub.plugin;

import static dev.momohub.Texts.t;

import dev.momohub.plugin.Atlas.*;
import java.util.*;
import java.util.concurrent.*;

public final class Navigator {
    private static final Executor WORK=Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("MomoHub route").factory());
    static final class Book {
        Map<String,Point> stars=new LinkedHashMap<>();
        Set<String> visited=new LinkedHashSet<>();
        List<Point> stops=List.of();
        boolean island=true;
        int count=10;
    }
    private final Plugins owner;
    private final Definition definition;
    public static final String OVERWORLD="minecraft:overworld", NETHER="minecraft:the_nether";
    private final Book book;
    public final String dimension;
    private volatile int generation;
    private Index cache;
    private Group cached;
    private Point priority;
    public Group selected;
    public boolean loading;
    public String error="";
    public List<Point> results=List.of(),plan=List.of();

    Navigator(Plugins owner,Definition definition,Book book,String dimension) {
        this.owner=owner; this.definition=definition; this.book=book;this.dimension=dimension;
    }
    public String id() { return definition.id(); }
    public List<Group> groups() {
        return definition.groups().stream().filter(g->g.dimension().equals(dimension)).toList();
    }
    public List<Point> favorites() { return List.copyOf(book.stars.values()); }
    public boolean starred(Point p) { return book.stars.containsKey(p.token()); }
    public void star(Point p) {
        if(starred(p)) book.stars.remove(p.token()); else book.stars.put(p.token(),p);
        owner.save();
    }
    public int count() { return Math.clamp(book.count,1,Atlas.MAX_STOPS); }
    public void count(int count) { book.count=Math.clamp(count,1,Atlas.MAX_STOPS);owner.save(); }
    public void search(Group g,boolean routing) {
        int count=count();
        selected=g;
        int request=++generation;
        plan=results=List.of();
        error="";
        loading=g!=null;
        owner.revision++;
        if(g==null) return;
        var visited=Set.copyOf(book.visited);
        double x=owner.x,z=owner.z;
        WORK.execute(()->{
            if(request!=generation) return;
            try {
                if(!g.equals(cached)) {
                    cache=new Index(owner.path(id()),definition.groups().indexOf(g),g);
                    cached=g;
                }
                List<Point> nearest=cache.nearest(x,z,visited,Math.max(60,count));
                var route=routing ? Atlas.route(nearest.subList(0,Math.min(count,nearest.size())),x,z,null):List.<Point>of();
                owner.complete(()->{
                    if(request==generation) { loading=false;results=nearest;plan=route; }
                });
            } catch(Exception e) {
                owner.complete(()->{ if(request==generation) {loading=false;error=t("ui.could_not_read_coordinates","坐标读取失败");} });
            }
        });
    }
    public static String linkedDimension(String dim) {
        if(OVERWORLD.equals(dim)) return NETHER;
        if(NETHER.equals(dim)) return OVERWORLD;
        return null;
    }
    public boolean projected() { return !dimension.equals(owner.dimension); }
    public Point display(Point point) {
        if(!projected()) return point;
        int x=NETHER.equals(dimension)?point.x()*8:Math.floorDiv(point.x(),8);
        int z=NETHER.equals(dimension)?point.z()*8:Math.floorDiv(point.z(),8);
        return new Point(point.key(),point.name(),x,0,z,0);
    }
    public String displayCoords(Point point) {
        return display(point).coords();
    }
    public String clipboardCoords(Point point,int playerY) {
        var shown=display(point);
        int y=shown.region()<0?shown.y():playerY;
        return shown.x()+" "+y+" "+shown.z();
    }
    public List<Point> stops() { return book.stops; }
    public boolean island() { return book.island; }
    public void island(boolean show) { book.island=show;owner.save(); }
    private int ordering;
    public void track(List<Point> points) {
        priority=null;
        ordering++;
        book.stops=List.copyOf(points);
        if(!points.isEmpty()) {
            owner.follow(this);
            island(true);
        } else owner.save();
        if(points!=plan && points.size()>1) reorder();
    }
    public void add(Point p) { addAll(List.of(p)); }
    public boolean addAll(List<Point> incoming) {
        Map<String,Point> unique=new LinkedHashMap<>();
        for(Point p:book.stops) unique.put(p.token(),p);
        for(Point p:incoming) unique.putIfAbsent(p.token(),p);
        if(unique.size()>Atlas.MAX_STOPS) return false;
        if(book.stops.isEmpty() && incoming==plan && unique.size()==plan.size()) {
            track(plan);
            return true;
        }
        book.stops=List.copyOf(unique.values());
        owner.follow(this);
        book.island=true;
        reorder();
        return true;
    }
    public void first(Point p) {
        if(!book.stops.contains(p)) return;
        priority=p;
        var ordered=new ArrayList<>(book.stops);
        ordered.remove(p);ordered.addFirst(p);
        book.stops=List.copyOf(ordered);
        reorder();
    }
    public void skip(Point p) {
        if(!book.stops.contains(p)) return;
        remember(p);
        reorder();
    }
    private void remember(Point p) {
        if(p.equals(priority)) priority=null;
        book.visited.add(p.token());
        results=results.stream().filter(q->!q.token().equals(p.token())).toList();
        plan=plan.stream().filter(q->!q.token().equals(p.token())).toList();
        book.stops=book.stops.stream().filter(q->!q.equals(p)).toList();
    }
    public void clearVisited() { book.visited.clear();owner.save();if(selected!=null) search(selected,false); }
    public int visitedCount() { return book.visited.size(); }
    private void reorder() {
        int ticket=++ordering;
        List<Point> snapshot=book.stops;
        Point pinned=priority;
        double scale=projected()?(NETHER.equals(dimension)?0.125:8):1;
        double x=owner.x*scale,z=owner.z*scale;
        if(snapshot.size()<=10) book.stops=Atlas.route(snapshot,x,z,pinned);
        else WORK.execute(()->{
            var solved=Atlas.route(snapshot,x,z,pinned);
            owner.complete(()->{
                if(owner.sessionCurrent(this) && ticket==ordering && book.stops==snapshot) {
                    book.stops=solved;owner.save();
                }
            });
        });
        owner.save();
    }
    void arrive() {
        if(projected()) return;
        boolean changed=false;
        for(var p:book.stops) if(p.reached(owner.x,owner.z)) { remember(p);changed=true; }
        if(changed) reorder();
    }
}
