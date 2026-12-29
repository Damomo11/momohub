package dev.momohub.plugin;

import com.google.gson.Gson;
import dev.momohub.plugin.Atlas.*;
import dev.momohub.ui.IslandArt;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import java.security.MessageDigest;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class PluginTest {
    @TempDir Path root;
    private Plugins running;
    @AfterEach void stop() { if(running!=null) running.close(); }
    private static final String WORLD="minecraft:overworld";
    private static final String SOURCE="test/atlas";
    private static Point at(int x,int z) { return new Point("test:one","结构",x,70,z,-1); }
    @Test void identifiesNewerAndRebuiltPackagesWithoutDowngrading() {
        var installed=new Plugins.Entry("sample","Sample","1.2.0","old",1);
        assertTrue(new Plugins.Entry("sample","Sample","1.10.0","new",1).canUpdate(installed));
        assertTrue(new Plugins.Entry("sample","Sample","1.2.0","new",1).canUpdate(installed));
        assertFalse(new Plugins.Entry("sample","Sample","1.1.9","new",1).canUpdate(installed));
        assertFalse(new Plugins.Entry("sample","Sample","1.2.0","old",1).canUpdate(installed));
    }

    @Test void fabricAddOnRequiresRestartBeforeItsBindingCanRun() throws Exception {
        var store=running=new Plugins(root);
        store.position("test",WORLD,0,0);
        var bytes=new ByteArrayOutputStream();
        try(var zip=new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("fabric.mod.json"));
            zip.write("""
                {"id":"momohub_plugin_native_fixture","environment":"client","version":"1.0.0"}
                """.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        byte[] jar=bytes.toByteArray();
        var entry=new Plugins.Entry("native-fixture","Fixture","1.0.0",
            HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(jar)),jar.length,"0.2.5","fabric");
        store.accept(SOURCE,entry,store.unpack(SOURCE,entry,jar),"test");
        assertArrayEquals(jar,Files.readAllBytes(root.resolve("mods/momohub_plugin_native_fixture.jar")));
        assertTrue(store.restartRequired(entry.id()));
        store.bind(entry.id(),true);
        assertFalse(store.enabled(entry.id()));
        PluginExtension.register(entry.id(),new PluginExtension("1.0.0",List.of(),List.of()));
        assertFalse(store.restartRequired(entry.id()));
        assertTrue(store.enabled(entry.id()));
    }
    private static double length(List<Point> stops,double x,double z) {
        double d=0;
        for(var p:stops) { d+=p.distance(x,z);x=p.x();z=p.z(); }
        return d;
    }
    private double brute(List<Point> points,int x,int z) {
        if(points.isEmpty()) return 0;
        double best=Double.POSITIVE_INFINITY;
        for(var p:points) {
            var next=new ArrayList<>(points);
            next.remove(p);
            best=Math.min(best,p.distance(x,z)+brute(next,p.x(),p.z()));
        }
        return best;
    }
    @Test void exactRouteAndPriority() {
        var points=List.of(at(4,60),at(45,6),at(-10,3),at(0,-3),at(12,50),at(-16,0),at(-15,2));
        assertEquals(brute(points,0,0),length(Atlas.route(points,0,0,null),0,0),0.00001);
        var first=points.get(4);
        var choices=new ArrayList<>(points);
        choices.remove(first);
        var route=Atlas.route(points,0,0,first);
        assertEquals(first,route.getFirst());
        assertEquals(first.distance(0,0)+brute(choices,12,50),length(route,0,0),0.00001);
    }
    @Test void customCountsAndLongRoutes() throws Exception {
        var store=fixture();
        var n=store.open("sample");
        n.count(15);
        n.search(n.groups().getFirst(),true);
        waitFor(store,()->n.loading);
        assertEquals(15,n.plan.size());
        n.track(n.plan);
        assertEquals(15,n.stops().size());
        assertTrue(n.addAll(List.of(at(500,0),at(1050,0))));
        assertEquals(16,n.stops().size());
        var big=java.util.stream.IntStream.range(0,Atlas.MAX_STOPS).mapToObj(i->at(i*51,i%23)).toList();
        assertFalse(n.addAll(big));assertEquals(16,n.stops().size());
        var path=Atlas.route(big,0,0,big.getLast());
        assertEquals(big.getLast(),path.getFirst());
        assertEquals(new HashSet<>(big),new HashSet<>(path));
        n.count(-1);assertEquals(1,n.count());
        n.count(1000);assertEquals(Atlas.MAX_STOPS,n.count());
    }
    @Test void sourceValidationAndEmptyDefault() {
        var store=running=new Plugins(root);
        assertTrue(store.sources().isEmpty());
        assertEquals(SOURCE,Plugins.source("https://github.com/Test/Atlas.git"));
        for(String s:List.of("../abc","https://example.org/x","a/x/../z","a/b?t","file:///a/b"))
            assertThrows(IllegalArgumentException.class,()->Plugins.source(s));
    }
    private Plugins fixture() throws Exception {
        var store=running=new Plugins(root);
        var g=new Group(WORLD,"结构","test:one",false,20);
        var b=new Group(WORLD,"群系","test:two",true,3);
        var def=new Definition(1,"sample","插件","1.0",List.of(g,b),"minecraft:cow");
        var result=new ByteArrayOutputStream();
        try(var zip=new ZipOutputStream(result)) {
            zip.putNextEntry(new ZipEntry("plugin.json"));
            zip.write(new Gson().toJson(def).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            zip.putNextEntry(new ZipEntry("0"));
            var stream=new DataOutputStream(zip);
            for(int i=0;i<20;i++) {stream.writeInt(i*50);stream.writeShort(70);stream.writeInt(0);}
            zip.putNextEntry(new ZipEntry("1"));
            for(int i=0;i<3;i++) {
                stream.writeShort(i==2?6:i-3); stream.writeShort(-3);stream.writeShort(4);stream.writeInt(i==2?2:0);
            }
        }
        var bytes=result.toByteArray();
        var entry=new Plugins.Entry(def.id(),def.name(),def.version(),HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)),bytes.length);
        store.position("test",WORLD,0,0);
        store.accept(SOURCE,entry,store.unpack(SOURCE,entry,bytes),"test");
        bytes[0]++;
        assertThrows(IOException.class,()->store.unpack(SOURCE,entry,bytes));
        return store;
    }
    private static void waitFor(Plugins store,java.util.function.BooleanSupplier busy) throws Exception {
        long end=System.nanoTime()+10_000_000_000L;
        while(busy.getAsBoolean() && System.nanoTime()<end) {Thread.sleep(5);store.pump();}
        assertFalse(busy.getAsBoolean());
    }
    @Test void progressAndIsolation() throws Exception {
        var store=fixture();
        assertEquals("minecraft:cow",store.tradeEntity());
        var n=store.open("sample");
        n.search(n.groups().getFirst(),true);
        waitFor(store,()->n.loading);
        assertEquals(10,n.plan.size());
        assertEquals(100,n.plan.getFirst().x());
        n.track(n.plan);
        n.star(n.stops().getFirst());
        n.first(n.stops().getLast());
        assertEquals(550,n.stops().getFirst().x());
        n.skip(n.stops().getFirst());
        store.position("test",WORLD,50,0);
        assertEquals(8,n.stops().size());
        assertEquals(1,n.favorites().size());
        n.search(n.groups().getFirst(),false);
        waitFor(store,()->n.loading);
        assertEquals(150,n.results.getFirst().x());
        assertTrue(n.results.stream().noneMatch(p->p.x()==550));
        store.position("test","minecraft:the_end",50,0);
        assertTrue(store.active.stops().isEmpty());
        store.position("elsewhere",WORLD,50,0);
        assertNull(store.active);
        assertNull(store.tradeEntity());
        store.position("test",WORLD,50,0);
        assertEquals(8,store.active.stops().size());
        for(var p:store.active.stops()) store.position("test",WORLD,p.x(),p.z());
        assertTrue(store.active.stops().isEmpty());
        store.uninstall("sample");
        waitFor(store,()->store.busy);
        assertNull(store.tradeEntity());
        assertFalse(Files.exists(root.resolve("sample.mhp")));
        assertNull(store.active);
    }
    @Test void arrivesAtFiftyBlocksAndContinuesToTheNextStop() throws Exception {
        var store=fixture();
        var nav=store.open("sample");
        var first=new Point("test:one","结构",100,64,100,-1);
        var next=new Point("test:two","群系",224,0,96,1);
        nav.track(List.of(first,next));

        store.position("test",WORLD,69.9,60);
        assertEquals(List.of(first,next),nav.stops());
        store.position("test",WORLD,70,60);
        assertEquals(List.of(next),nav.stops());
        assertEquals(1,nav.visitedCount());
        store.position("test",WORLD,174,96);
        assertTrue(nav.stops().isEmpty());
        assertEquals(2,nav.visitedCount());
        assertEquals("100 64 100",nav.clipboardCoords(first,70));
        assertEquals("224 -20 96",nav.clipboardCoords(next,-20));
    }
    @Test void islandCoordinatesHaveTheirOwnClickTarget() {
        double y=IslandArt.HEADER+IslandArt.ROW*1.5;
        assertEquals(IslandArt.COPY_HIT+1,IslandArt.hit(184,y,2));
        assertEquals(IslandArt.COPY_HIT+1,IslandArt.hit(330,y,2));
        assertEquals(1,IslandArt.hit(376,y,2));
        assertEquals(IslandArt.SKIP_HIT+1,IslandArt.hit(421,y,2));
        assertEquals(-1,IslandArt.hit(184,y,1));
    }
    @Test void followsRoutesAcrossOverworldAndNetherWithoutCompletingProjectedStops() throws Exception {
        var store=fixture();
        var overworld=store.open("sample");
        var target=at(-801,1600);
        overworld.track(List.of(target));
        store.position("test",Navigator.NETHER,-101,200);
        var projected=store.tracking();
        assertEquals(WORLD,projected.dimension);
        assertEquals(-101,projected.display(target).x());
        assertEquals(200,projected.display(target).z());
        assertEquals("-101 62 200",projected.clipboardCoords(target,62));
        assertEquals(List.of(target),projected.stops());

        var nether=store.active;
        var netherTarget=at(-110,250);
        nether.track(List.of(netherTarget));
        store.position("test",WORLD,-880,2000);
        assertEquals(Navigator.NETHER,store.tracking().dimension);
        assertEquals(-880,store.tracking().display(netherTarget).x());
        assertEquals(2000,store.tracking().display(netherTarget).z());
        assertEquals(List.of(netherTarget),store.tracking().stops());

        store.position("test",Navigator.NETHER,-110,250);
        assertTrue(store.active.stops().isEmpty());
        store.position("test",WORLD,-801,1600);
        assertTrue(store.active.stops().isEmpty());
    }

    @Test void searchAcceptsChineseAndListSupportsMiddleAndScrollbarDrag() throws Exception {
        var store=fixture();
        var prefs=new dev.momohub.Preferences();
        prefs.plugins=store;
        var hub=new dev.momohub.ui.Hub(prefs,new dev.momohub.update.Updates(null,null),()->{});
        var frame=new java.awt.image.BufferedImage(dev.momohub.ui.Hub.CANVAS_W,
            dev.momohub.ui.Hub.CANVAS_H,java.awt.image.BufferedImage.TYPE_INT_ARGB);
        hub.openPlugin("sample");
        hub.paint(frame);
        assertTrue(hub.click(139,242,0));
        hub.type("结构");
        hub.enter();
        var nav=store.active;
        waitFor(store,()->nav.loading);
        assertEquals("test:one",nav.selected.key());

        hub.paint(frame);
        assertTrue(hub.click(200,445,2));
        assertTrue(hub.drag(200,329,2));
        assertTrue(hub.release(200,329,2));
        hub.paint(frame);
        assertTrue(hub.click(85,301,0));
        assertTrue(nav.starred(nav.results.get(2)));

        hub.paint(frame);
        assertTrue(hub.click(748,281,0));
        assertTrue(hub.drag(748,552,0));
        assertTrue(hub.release(748,552,0));
        hub.paint(frame);
        assertTrue(hub.click(85,301,0));
        assertTrue(nav.starred(nav.results.get(nav.results.size()-5)));
    }

    @Test void restart() throws Exception {
        var store=fixture();
        var nav=store.open("sample");
        nav.count(23);
        nav.star(at(200,0));
        nav.add(at(100,0));
        nav.island(false);
        store.close();
        running=new Plugins(root);
        running.position("test",WORLD,0,0);
        assertEquals(23,running.active.count());
        assertFalse(running.active.island());
        assertEquals(1,running.active.stops().size());
        assertTrue(running.active.starred(at(200,0)));
    }
    @Test void groupedBiomesAndStaleSearch() throws Exception {
        var store=fixture();
        var n=store.open("sample");
        n.search(n.groups().getFirst(),true);
        n.search(n.groups().getLast(),true);
        waitFor(store,()->n.loading);
        assertEquals(2,n.results.size());
        assertEquals(-96,n.results.getFirst().x());
        assertTrue(n.results.getFirst().reached(-46,32));
        assertFalse(n.results.getFirst().reached(-45,32));
    }
}
