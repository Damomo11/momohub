package dev.momohub.plugin;

import static dev.momohub.Texts.t;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import dev.momohub.update.Installer;
import java.util.zip.ZipFile;
import dev.momohub.update.Mirror;
import java.io.*;
import java.math.BigInteger;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

public final class Plugins implements AutoCloseable {
    public record Entry(String id,String name,String version,String sha256,int bytes,String minHub,String format) {
        public Entry(String id,String name,String version,String sha256,int bytes) {
            this(id,name,version,sha256,bytes,null,null);
        }
        public Entry(String id,String name,String version,String sha256,int bytes,String minHub) {
            this(id,name,version,sha256,bytes,minHub,null);
        }
        public boolean fabric() { return "fabric".equals(format); }
        String extension() { return fabric()?".jar":".mhp"; }
        String modId() { return "momohub_plugin_"+id.replace('-','_'); }
        public boolean compatible() {
            if(minHub==null) return true;
            int[] installed=versionParts(dev.momohub.BuildInfo.CURRENT.version());
            return Arrays.compare(installed,versionParts(minHub))>=0;
        }
        private static int[] versionParts(String version) {
            return Arrays.stream(version.split("\\.")).mapToInt(Integer::parseInt).toArray();
        }
        boolean canUpdate(Entry previous) {
            if(sha256.equals(previous.sha256)) return false;
            String[] current=version.split("\\.");
            String[] installed=previous.version.split("\\.");
            for(int i=0;i<Math.max(current.length,installed.length);i++) {
                var a=i<current.length?new BigInteger(current[i]):BigInteger.ZERO;
                var b=i<installed.length?new BigInteger(installed[i]):BigInteger.ZERO;
                int order=a.compareTo(b);
                if(order!=0) return order>0;
            }
            return true;
        }
    }
    public record Installed(String source,Entry entry) {}
    static final class State {
        Map<String,List<Entry>> sources=new LinkedHashMap<>();
        Map<String,Installed> installed=new LinkedHashMap<>();
        Map<String,Set<String>> bindings=new HashMap<>();
        Map<String,Navigator.Book> books=new HashMap<>();
        Map<String,String> following=new HashMap<>();
        Map<String,Map<String,Integer>> options=new HashMap<>();
    }
    private static final Gson JSON=new Gson();
    private final ExecutorService io=Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("MomoHub plugins").factory());
    private final ExecutorService writes=Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("MomoHub saves").factory());
    @Override public void close() {
        io.shutdownNow();
        writes.close();
    }
    private final Queue<Runnable> finished=new ConcurrentLinkedQueue<>();
    private final Path folder,mods;
    private static Plugins live;
    public static Plugins live() { return live; }
    public static void setLive(Plugins manager) { live=manager; }
    private final State state;
    private final Map<String,Atlas.Definition> definitions=new HashMap<>();
    private final Map<String,Navigator> sessions=new HashMap<>();
    public String server="",dimension="",notice="";
    public double x,z;
    public int revision,progress;
    public boolean busy;
    private boolean syncQueued;
    private int updateNotice;
    public Navigator active;
    public Plugins(Path folder) {
        this(folder,folder==null?null:folder.resolve("mods"));
    }
    public Plugins(Path folder,Path mods) {
        this.folder=folder;
        this.mods=mods;
        State saved=null;
        if(folder!=null && Files.exists(folder.resolve("state.json"))) {
            try { saved=JSON.fromJson(Files.readString(folder.resolve("state.json")),State.class); }
            catch(Exception e) { notice=t("ui.could_not_read_add_on_settings","插件设置读取失败"); }
        }
        state=saved==null?new State():saved;
        for(var item:state.installed.values()) {
            try {
                var entry=item.entry();
                validate(entry);
                var def=entry.fabric()?fabricDefinition(entry,fabricPath(entry)):Atlas.read(path(entry.id()));
                if(entry.id().equals(def.id())) definitions.put(def.id(),def);
            } catch(Exception e) { notice=t("ui.add_on_file_is_missing_or_damaged","插件文件缺失或损坏"); }
        }
    }
    public Map<String,List<Entry>> sources() { return Collections.unmodifiableMap(state.sources); }
    public Map<String,Installed> installed() { return Collections.unmodifiableMap(state.installed); }
    public Entry availableUpdate(Installed installed) {
        for(Entry entry:state.sources.getOrDefault(installed.source(),List.of()))
            if(entry.id().equals(installed.entry().id()) && entry.canUpdate(installed.entry())) return entry;
        return null;
    }
    public int updateCount() {
        return (int)state.installed.values().stream().filter(installed->availableUpdate(installed)!=null).count();
    }
    public int takeUpdateNotice() {
        int count=updateNotice;
        updateNotice=0;
        return count;
    }
    public Atlas.Definition definition(String id) { return definitions.get(id); }
    public PluginExtension extension(String id) {
        Installed installed=state.installed.get(id);
        if(installed==null || !installed.entry().fabric()) return null;
        PluginExtension extension=PluginExtension.find(id);
        return extension!=null && extension.version().equals(installed.entry().version())?extension:null;
    }
    public boolean restartRequired(String id) {
        Installed item=state.installed.get(id);
        return item!=null && item.entry().fabric() && extension(id)==null;
    }
    private Path fabricPath(Entry entry) { return mods.resolve(entry.modId()+".jar"); }
    Path path(String id) { return folder.resolve(id+".mhp"); }
    public void pump() {
        Runnable task;
        while((task=finished.poll())!=null) { task.run(); revision++; }
        if(syncQueued && !busy) {
            syncQueued=false;
            refreshSavedSources();
        }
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
            } catch(IOException e) { finished.add(()->notice=t("ui.could_not_save_add_on_settings","插件设置保存失败")); }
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
        return !server.isEmpty() && definitions.containsKey(id) && !restartRequired(id) && state.bindings.getOrDefault(server,Set.of()).contains(id);
    }
    public void bind(String id,boolean on) {
        if(server.isEmpty()) { notice=t("ui.join_a_world_first","请先进入服务器或世界"); return; }
        var ids=state.bindings.computeIfAbsent(server,k->new LinkedHashSet<>());
        if(on) {
            var def=definition(id);
            if(def==null) return;
            ids.removeIf(key->definition(key)!=null && def.tradeEntity()!=null && definition(key).tradeEntity()!=null);
            ids.add(id);
        } else ids.remove(id);
        if(active!=null && !enabled(active.id())) active=null;
        notice="";
        save();
    }
    public int option(String id,String key,int fallback) {
        return state.options.getOrDefault(followKey(id),Map.of()).getOrDefault(key,fallback);
    }
    public void setOption(String id,String key,int value) {
        state.options.computeIfAbsent(followKey(id),ignored->new HashMap<>()).put(key,value);
        save();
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
            e.format()!=null && !e.fabric() ||
            e.version.length()>24 || !e.version.matches("[0-9]+(\\.[0-9]+)*") ||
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
    private List<Entry> readCatalog(String repo) throws IOException {
        var list=List.of(JSON.fromJson(new String(fetch(repo,"catalog.json",131072),StandardCharsets.UTF_8),Entry[].class));
        if(list.size()>200) throw new IOException("Too many catalog entries");
        var seen=new HashSet<String>();
        for(Entry entry:list) {
            validate(entry);
            if(!seen.add(entry.id())) throw new IOException("Duplicate plugin ID");
        }
        return list;
    }
    public void syncOnJoin() {
        syncQueued=!state.sources.isEmpty();
        updateNotice=0;
    }
    private void refreshSavedSources() {
        var sources=List.copyOf(state.sources.keySet());
        if(sources.isEmpty()) return;
        background(()->{
            var refreshed=new LinkedHashMap<String,List<Entry>>();
            for(String repo:sources) {
                if(Thread.currentThread().isInterrupted()) break;
                try { refreshed.put(repo,readCatalog(repo)); }
                catch(IOException | RuntimeException e) {
                    System.getLogger("MomoHub").log(System.Logger.Level.WARNING,
                        "Plugin catalog "+repo+": "+e.getMessage());
                }
            }
            if(refreshed.isEmpty()) throw new IOException("No plugin source could be refreshed");
            return refreshed;
        },refreshed->{
            state.sources.putAll(refreshed);
            updateNotice=updateCount();
            notice=refreshed.size()==sources.size()?t("ui.add_on_sources_synced","插件源已同步"):t("ui.some_add_on_sources_could_not_sync","部分插件源同步失败");
            save();
        },t("ui.could_not_sync_add_on_sources_try_again","插件源同步失败，可手动重试"));
    }
    public void refresh(String value) {
        String repo;
        try { repo=source(value); }
        catch(Exception e) { notice=t("ui.enter_a_github_repository","请输入 GitHub 仓库地址");revision++;return; }
        background(()->readCatalog(repo),list->{state.sources.put(repo,list); save();notice=t("plugin.synced_count","已同步 %s 个插件",list.size());},
            t("ui.could_not_read_the_source_check_its_address_and_your_connection","无法读取插件源，请检查地址或网络"));
    }
    public void removeSource(String repo) {
        if(!busy) { state.sources.remove(repo); notice=""; save(); }
    }
    public void install(String repo,Entry e) {
        if(!state.sources.getOrDefault(repo,List.of()).contains(e)) return;
        if(!e.compatible()) {
            notice=t("plugin.minimum_version","需先更新 MomoHub 至 %s",e.minHub());
            revision++;
            return;
        }
        if(state.installed.containsKey(e.id) && !state.installed.get(e.id).source.equals(repo)) {
            notice=t("ui.another_source_installed_this_add_on_uninstall_it_first","其他源有同名插件，请先卸载");return;
        }
        String host=server;
        boolean replaceManagedJar=state.installed.containsKey(e.id) && state.installed.get(e.id).entry().fabric();
        background(()->unpack(repo,e,fetch(repo,e.id+e.extension(),e.bytes),replaceManagedJar),
            d->accept(repo,e,d,host),t("ui.download_or_verification_failed_refresh_sources_and_try_again","下载或校验失败，请刷新插件源后重试"));
    }
    Atlas.Definition unpack(String repo,Entry e,byte[] bytes) throws Exception {
        return unpack(repo,e,bytes,false);
    }

    private Atlas.Definition unpack(String repo,Entry e,byte[] bytes,boolean replaceManagedJar) throws Exception {
        source(repo); validate(e);
        if(bytes.length!=e.bytes || !HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)).equals(e.sha256))
            throw new IOException();
        Files.createDirectories(folder);
        Path temp=Files.createTempFile(folder,"download-", ".tmp");
        try {
            Files.write(temp,bytes);
            if(e.fabric()) {
                Atlas.Definition def=fabricDefinition(e,temp);
                Files.createDirectories(mods);
                Path target=fabricPath(e);
                if(Files.exists(target)) {
                    if(!replaceManagedJar) throw new IOException("A manually installed add-on uses this file name");
                    Installer.schedule(target,mods,bytes,e.sha256());
                } else Files.move(temp,target);
                return def;
            }
            var def=Atlas.read(temp);
            if(!def.id().equals(e.id) || !def.version().equals(e.version) || !def.name().equals(e.name)) throw new IOException();
            Files.move(temp,path(e.id),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            return def;
        } finally { Files.deleteIfExists(temp); }
    }
    private static Atlas.Definition fabricDefinition(Entry entry,Path file) throws IOException {
        try(var jar=new ZipFile(file.toFile())) {
            var metadata=jar.getEntry("fabric.mod.json");
            if(metadata==null || metadata.getSize()>65536) throw new IOException("Missing add-on metadata");
            var json=JsonParser.parseString(new String(jar.getInputStream(metadata).readNBytes(65537),StandardCharsets.UTF_8)).getAsJsonObject();
            if(!entry.modId().equals(json.get("id").getAsString()) || !entry.version().equals(json.get("version").getAsString())
                || !"client".equals(json.get("environment").getAsString())) throw new IOException("Unexpected add-on metadata");
            return new Atlas.Definition(1,entry.id(),entry.name(),entry.version(),List.of(),null);
        }
    }

    void accept(String repo,Entry e,Atlas.Definition d,String host) {
        boolean firstInstall=!state.installed.containsKey(e.id);
        boolean wasActive=active!=null && active.id().equals(e.id);
        if(wasActive) active=null;
        sessions.values().removeIf(nav->nav.id().equals(e.id));
        definitions.put(e.id,d);
        state.installed.put(e.id,new Installed(repo,e));
        if(firstInstall && !e.fabric() && !host.isEmpty() && server.equals(host)) bind(e.id,true);
        if(wasActive && !d.groups().isEmpty() && enabled(e.id)) open(e.id);
        notice=e.fabric()?t("ui.restart_minecraft_to_apply","重启游戏后生效"):
            firstInstall?t("plugin.installed_name","已安装 %s",e.name):t("plugin.updated_name","已更新 %s",e.name);
        save();
    }
    public void uninstall(String id) {
        if(!id.matches("[a-z][a-z0-9-]{0,47}")) return;
        if(busy || !state.installed.containsKey(id)) return;
        var entry=state.installed.get(id).entry();
        background(()->{
            if(!entry.fabric()) return Files.deleteIfExists(path(id));
            Path jar=fabricPath(entry);
            if(Files.isRegularFile(jar)) Installer.scheduleRemoval(jar,mods);
            return true;
        },deleted->{
            definitions.remove(id);sessions.values().removeIf(nav->nav.id().equals(id));
            state.installed.remove(id);
            state.bindings.values().forEach(ids->ids.remove(id));
            if(active!=null && active.id().equals(id)) active=null;
            notice=entry.fabric()?t("ui.restart_minecraft_to_finish_uninstalling","重启游戏后完成卸载"):t("ui.uninstalled","已卸载");save();
        },t("ui.uninstall_failed_try_again_later","卸载失败，请稍后重试"));
    }
    void complete(Runnable task) { finished.add(task); }
}
