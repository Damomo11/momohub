package dev.momohub.plugin;

import com.google.gson.Gson;
import dev.momohub.update.Mirror;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

public final class Plugins implements AutoCloseable {
    public record Entry(String id,String name,String version,String sha256,int bytes,String minHub) {
        public Entry(String id,String name,String version,String sha256,int bytes) {
            this(id,name,version,sha256,bytes,null);
        }
        public boolean compatible() {
            if(minHub==null) return true;
            int[] installed=versionParts(dev.momohub.BuildInfo.CURRENT.version());
            return Arrays.compare(installed,versionParts(minHub))>=0;
        }
        private static int[] versionParts(String version) {
            return Arrays.stream(version.split("\\.")).mapToInt(Integer::parseInt).toArray();
        }
    }
    public record Installed(String source,Entry entry) {}
    public record PortalOptions(boolean enchanted,int rangeTenths) {
        public static final int MIN_RANGE=10, MAX_RANGE=640;
        public static final PortalOptions DEFAULT=new PortalOptions(false,45);
        public int range() { return Math.clamp(rangeTenths,MIN_RANGE,MAX_RANGE); }
    }
    public record PortalFeature(String id,Atlas.PortalRule rule,PortalOptions options) {}
    static final class State {
        Map<String,List<Entry>> sources=new LinkedHashMap<>();
        Map<String,Installed> installed=new LinkedHashMap<>();
        Map<String,Set<String>> bindings=new HashMap<>();
        Map<String,Navigator.Book> books=new HashMap<>();
        Map<String,String> following=new HashMap<>();
        Map<String,PortalOptions> portalOptions=new HashMap<>();
    }
    private static final Gson JSON=new Gson();
    private final ExecutorService io=Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("MomoHub plugins").factory());
    private final ExecutorService writes=Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("MomoHub saves").factory());
    @Override public void close() {
        io.shutdownNow();
        writes.close();
    }
    private final Queue<Runnable> finished=new ConcurrentLinkedQueue<>();
    private final Path folder;
    private final State state;
    private final Map<String,Atlas.Definition> definitions=new HashMap<>();
    private final Map<String,Navigator> sessions=new HashMap<>();
    public String server="",dimension="",notice="";
    public double x,z;
    public int revision,progress;
    public boolean busy;
    public Navigator active;
    public Plugins(Path folder) {
        this.folder=folder;
        State saved=null;
        if(folder!=null && Files.exists(folder.resolve("state.json"))) {
            try { saved=JSON.fromJson(Files.readString(folder.resolve("state.json")),State.class); }
            catch(Exception e) { notice="插件设置读取失败"; }
        }
        state=saved==null?new State():saved;
        for(var item:state.installed.values()) {
            try {
                var entry=item.entry();
                validate(entry);
                var def=Atlas.read(path(entry.id()));
                if(entry.id().equals(def.id())) definitions.put(def.id(),def);
            } catch(Exception e) { notice="插件文件缺失或损坏"; }
        }
    }
    public Map<String,List<Entry>> sources() { return Collections.unmodifiableMap(state.sources); }
    public Map<String,Installed> installed() { return Collections.unmodifiableMap(state.installed); }
    public Atlas.Definition definition(String id) { return definitions.get(id); }
    Path path(String id) { return folder.resolve(id+".mhp"); }
    public void pump() {
        Runnable task;
        while((task=finished.poll())!=null) { task.run(); revision++; }
    }
    public void save() {
        revision++;
        if(folder==null) return;
        String data=JSON.toJson(state);
        writes.execute(()->{
            try {
                Files.createDirectories(folder);
                Path temp=Files.writeString(folder.resolve("state.tmp"),data);
                Files.move(temp,folder.resolve("state.json"),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
            } catch(IOException e) { finished.add(()->notice="插件设置保存失败"); }
        });
    }
    public void position(String host,String dim,double px,double pz) {
        pump();
        if(!host.equals(server) || !dim.equals(dimension)) {
            active=null;
            sessions.clear();
            server=host; dimension=dim;
            revision++;
            for(String id:definitions.keySet()) if(enabled(id) && !definition(id).groups().isEmpty()) open(id);
        }
        x=px; z=pz;
        Navigator tracking=tracking();
        if(tracking!=null) tracking.arrive();
    }
    public boolean enabled(String id) {
        return !server.isEmpty() && definitions.containsKey(id) && state.bindings.getOrDefault(server,Set.of()).contains(id);
    }
    public void bind(String id,boolean on) {
        if(server.isEmpty()) { notice="请先进入服务器或世界"; return; }
        var ids=state.bindings.computeIfAbsent(server,k->new LinkedHashSet<>());
        if(on) {
            var def=definition(id);
            if(def==null) return;
            ids.removeIf(key->definition(key)!=null && def.tradeEntity()!=null && definition(key).tradeEntity()!=null);
            if(def.portalCleanup()!=null) ids.removeIf(key->definition(key)!=null && definition(key).portalCleanup()!=null);
            ids.add(id);
        } else ids.remove(id);
        if(active!=null && !enabled(active.id())) active=null;
        notice="";
        save();
    }
    public PortalOptions portalOptions(String id) {
        return state.portalOptions.getOrDefault(followKey(id),PortalOptions.DEFAULT);
    }
    public void portalOptions(String id,PortalOptions options) {
        state.portalOptions.put(followKey(id),options);
        save();
    }
    public PortalFeature portalFeature() {
        for(String id:state.bindings.getOrDefault(server,Set.of())) {
            var definition=definitions.get(id);
            if(definition!=null && definition.portalCleanup()!=null)
                return new PortalFeature(id,definition.portalCleanup(),portalOptions(id));
        }
        return null;
    }
    public String tradeEntity() {
        for(String id:state.bindings.getOrDefault(server,Set.of()))
            if(enabled(id) && definition(id).tradeEntity()!=null) return definition(id).tradeEntity();
        return null;
    }
    public Navigator open(String id) {
        if(!enabled(id)) return null;
        active=navigator(id,dimension);
        revision++;
        return active;
    }
    private Navigator navigator(String id,String dim) {
        String key=JSON.toJson(List.of(id,server,dim));
        return sessions.computeIfAbsent(key,k->new Navigator(this,definition(id),
            state.books.computeIfAbsent(key,t->new Navigator.Book()),dim));
    }
    private String followKey(String id) { return JSON.toJson(List.of(id,server)); }
    void follow(Navigator nav) { state.following.put(followKey(nav.id()),nav.dimension); }
    boolean sessionCurrent(Navigator nav) { return sessions.containsValue(nav); }

    public Navigator tracking() {
        if(active==null) return null;
        String id=active.id();
        String otherDim=Navigator.linkedDimension(dimension);
        if(otherDim==null) return active;
        var otherKey=JSON.toJson(List.of(id,server,otherDim));
        var otherBook=state.books.get(otherKey);
        if(otherBook==null || otherBook.stops.isEmpty()) return active;
        if(active.stops().isEmpty() || otherDim.equals(state.following.get(followKey(id))))
            return navigator(id,otherDim);
        return active;
    }
    public static String source(String value) {
        String s=value.trim().replaceFirst("(?i)^https://github[.]com/","").replaceFirst("/$","").replaceFirst("[.]git$","");
        if(!s.matches("[a-zA-Z0-9-]{1,39}/[a-zA-Z0-9_-][a-zA-Z0-9_.-]{0,99}")) throw new IllegalArgumentException();
        return s.toLowerCase(Locale.ROOT);
    }
    private static void validate(Entry e) {
        if(!e.id.matches("[a-z][a-z0-9-]{0,47}") || !e.sha256.matches("[0-9a-f]{64}") ||
            e.bytes<=0 || e.bytes>48*1024*1024 || e.name.isBlank() || e.name.length()>48 ||
            !e.version.matches("[0-9.]{1,24}") ||
            e.minHub()!=null && !e.minHub().matches("[0-9]{1,8}(\\.[0-9]{1,8}){2}")) throw new IllegalArgumentException();
    }
    private <T> void background(Callable<T> fetch,Consumer<T> accept,String error) {
        if(busy) return;
        busy=true; notice=""; progress=0; revision++;
        io.execute(()->{
            try {
                T result=fetch.call();
                finished.add(()->{busy=false;accept.accept(result);});
            } catch(Exception e) { finished.add(()->{busy=false;notice=error;}); }
        });
    }
    private byte[] fetch(String repo,String filename,int limit) throws IOException {
        String safe=source(repo);
        try {
            var c=(HttpURLConnection)URI.create("https://raw.githubusercontent.com/"+safe+"/main/"+filename).toURL().openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(5000);
            c.setReadTimeout(12000);
            long deadline=System.nanoTime()+90_000_000_000L;
            try {
                if(c.getResponseCode()!=200 || c.getContentLengthLong()>limit) throw new IOException();
                try(var stream=c.getInputStream();var out=new ByteArrayOutputStream()) {
                    byte[] buf=new byte[32768];
                    for(int n;(n=stream.read(buf))!=-1;) {
                        if(out.size()+n>limit || System.nanoTime()>deadline) throw new IOException();
                        out.write(buf,0,n);
                        report(out.size(),limit);
                    }
                    return out.toByteArray();
                }
            } finally { c.disconnect(); }
        } catch(IOException e) {
            return Mirror.AUTO.fetch(safe+"/raw/refs/heads/main/"+filename,limit,n->report(n,limit));
        }
    }
    private int sent;
    private void report(int bytes,int total) {
        int pct=(int)(100L*bytes/total);
        if(sent!=pct) { sent=pct; finished.add(()->progress=pct); }
    }
    public void refresh(String value) {
        String repo;
        try { repo=source(value); }
        catch(Exception e) { notice="请输入 GitHub 仓库地址";revision++;return; }
        background(()->{
            var list=List.of(JSON.fromJson(new String(fetch(repo,"catalog.json",131072),StandardCharsets.UTF_8),Entry[].class));
            if(list.size()>200) throw new IOException();
            var seen=new HashSet<String>();
            for(var e:list) { validate(e); if(!seen.add(e.id)) throw new IOException(); }
            return list;
        },list->{state.sources.put(repo,list); save();notice="已同步 "+list.size()+" 个插件";},"无法读取插件源，请检查地址或网络");
    }
    public void removeSource(String repo) {
        if(!busy) { state.sources.remove(repo); notice=""; save(); }
    }
    public void install(String repo,Entry e) {
        if(!state.sources.getOrDefault(repo,List.of()).contains(e)) return;
        if(!e.compatible()) {
            notice="需先更新 MomoHub 至 "+e.minHub();
            revision++;
            return;
        }
        if(state.installed.containsKey(e.id) && !state.installed.get(e.id).source.equals(repo)) {
            notice="其他源有同名插件，请先卸载";return;
        }
        String host=server;
        background(()->unpack(repo,e,fetch(repo,e.id+".mhp",e.bytes)),d->accept(repo,e,d,host),"下载或校验失败，请刷新插件源后重试");
    }
    Atlas.Definition unpack(String repo,Entry e,byte[] bytes) throws Exception {
        source(repo); validate(e);
        if(bytes.length!=e.bytes || !HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)).equals(e.sha256))
            throw new IOException();
        Files.createDirectories(folder);
        Path temp=Files.createTempFile(folder,"download-", ".tmp");
        try {
            Files.write(temp,bytes);
            var def=Atlas.read(temp);
            if(!def.id().equals(e.id) || !def.version().equals(e.version) || !def.name().equals(e.name)) throw new IOException();
            Files.move(temp,path(e.id),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            return def;
        } finally { Files.deleteIfExists(temp); }
    }
    void accept(String repo,Entry e,Atlas.Definition d,String host) {
        if(active!=null && active.id().equals(e.id)) active=null;
        sessions.values().removeIf(nav->nav.id().equals(e.id));
        definitions.put(e.id,d);
        state.installed.put(e.id,new Installed(repo,e));
        if(d.portalCleanup()==null && !host.isEmpty() && server.equals(host)) bind(e.id,true);
        notice="已安装 "+e.name;
        save();
    }
    public void uninstall(String id) {
        if(!id.matches("[a-z][a-z0-9-]{0,47}")) return;
        if(busy || !state.installed.containsKey(id)) return;
        background(()->Files.deleteIfExists(path(id)),deleted->{
            definitions.remove(id);sessions.values().removeIf(nav->nav.id().equals(id));
            state.installed.remove(id);
            state.bindings.values().forEach(ids->ids.remove(id));
            if(active!=null && active.id().equals(id)) active=null;
            notice="已卸载";save();
        },"卸载失败，请稍后重试");
    }
    void complete(Runnable task) { finished.add(task); }
}