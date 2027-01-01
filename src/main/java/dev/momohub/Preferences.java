package dev.momohub;

import dev.momohub.carpet.CarpetOptions;
import dev.momohub.crossbow.CrossbowOptions;
import dev.momohub.reply.ReplyOptions;
import dev.momohub.reply.ReplyQueue;
import dev.momohub.soul.SoulOptions;
import dev.momohub.soul.SoulEngine;
import dev.momohub.ghast.GhastOptions;
import dev.momohub.players.PlayerOptions;
import dev.momohub.trade.TradeOptions;
import dev.momohub.vault.VaultOptions;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Set;
import static dev.momohub.Texts.t;

public final class Preferences {
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
    private transient Path file;
    private transient boolean invalid;
    public boolean automatic;
    public boolean autoReconnect=true;
    public int reconnectSeconds=10;
    public int mirror;
    public Set<String> favorites = new LinkedHashSet<>();
    public Set<String> hiddenModules = new LinkedHashSet<>();
    public java.util.concurrent.CopyOnWriteArraySet<String> enabled = new java.util.concurrent.CopyOnWriteArraySet<>();
    public java.util.Map<String,String> shortcuts = new java.util.LinkedHashMap<>();
    public int scale = 100;
    public int size = 1;
    public boolean feedback = true;
    public CarpetOptions carpet;
    public GhastOptions ghast;
    public PlayerOptions players = new PlayerOptions();
    public TradeOptions trade;
    public VaultOptions vault;
    public CrossbowOptions crossbow;
    public ReplyOptions reply;
    public SoulOptions soul;
    public StoreOptions store = new StoreOptions();
    public static final class StoreOptions {
        public boolean servux=true, cushion, quickShulker, showBoxes=true, autoReach=true;
        public int radius=32, reach=6, probeLimit=10;
        public int aisleAxis; // 0 auto, 1 east-west, 2 north-south
    }
    public transient Runnable syncStore=()->{};
    public transient Runnable buildStore=()->{};
    public transient Runnable calculateVaultPath=()->{};
    public transient Runnable clearVaultPath=()->{};
    public transient Runnable resetNearbyVaults=()->{};
    public transient java.util.function.Supplier<String> storeReach=()->t("store.join_for_reach","进入世界后读取");
    public transient java.util.function.Supplier<String> storePlan=()->t("store.join_for_plan","进入世界后计算");
    public final transient Automation automation=new Automation();
    public final transient ReplyQueue queue=new ReplyQueue();
    public transient dev.momohub.plugin.Plugins plugins;
    public transient SoulEngine camera;
    public transient String soulUnavailable=t("common.join_world","请先进入世界");
    public static final java.util.Map<String,String> ACTIONS=java.util.Map.of(
        "island","展开灵动岛","soul.home","镜头归位","soul.walk","本体走向准星","soul.snap","按住吸附视角");

    public CrossbowOptions crossbowOptions() {
        if(crossbow==null) crossbow=new CrossbowOptions();
        return crossbow;
    }
    public ReplyOptions replyOptions() {
        if(reply==null) reply=new ReplyOptions();
        return reply;
    }
    public SoulOptions soulOptions() {
        if(soul==null) soul=new SoulOptions();
        return soul;
    }
    public String unavailable(String id) {
        return switch(id) {
            case "soul" -> soulUnavailable;
            case "carpet" -> carpetUnavailable;
            default -> null;
        };
    }
    public transient boolean carpetActive;
    public transient String carpetUnavailable;
    public CarpetOptions carpetOptions() {
        if(carpet==null) carpet=new CarpetOptions();
        return carpet;
    }
    public GhastOptions ghastOptions() {
        if(ghast==null) ghast=new GhastOptions();
        return ghast;
    }
    public TradeOptions tradeOptions() {
        if(trade==null) trade=new TradeOptions();
        return trade;
    }
    public VaultOptions vaultOptions() {
        if(vault==null) vault=new VaultOptions();
        return vault;
    }
    private List<String> order = new ArrayList<>();

    public List<Feature> ordered() {
        var result=new ArrayList<Feature>();
        if(order!=null) for(String id:new LinkedHashSet<>(order)) {
            Feature.ALL.stream().filter(f->f.id().equals(id)).findFirst().ifPresent(result::add);
        }
        for(Feature f:Feature.ALL) if(!result.contains(f)) result.add(f);
        return result;
    }

    public void swap(Feature a,Feature b) {
        var current=ordered();
        Collections.swap(current,current.indexOf(a),current.indexOf(b));
        order=current.stream().map(Feature::id).toList();
    }

    public void resetModule(String id) {
        enabled.remove(id);
        shortcuts.remove(id);
        switch(id) {
            case "store" -> store=new StoreOptions();
            case "players" -> players=new PlayerOptions();
            case "soul" -> {
                shortcuts.keySet().removeIf(k->k.startsWith("soul."));
                if(camera!=null) camera.disconnect();
                var control=soulOptions().controlScroll;
                soul=new SoulOptions();
                soul.controlScroll=control;
                if(camera!=null) camera.configure(soul,this::save);
            }
            case "carpet" -> { carpetActive=false; carpet=new CarpetOptions(); }
            case "trade" -> trade=new TradeOptions();
            case "vault" -> vault=new VaultOptions();
            case "crossbow" -> crossbow=new CrossbowOptions();
            case "ghast" -> ghast=new GhastOptions();
            case "reply" -> { queue.clear(); reply=new ReplyOptions(); }
        }
    }

    public void resetOrder() { order=List.of(); }

    public boolean active(String id) {
        if(id.equals("soul")) return camera!=null && camera.active();
        return id.equals("carpet") ? carpetActive : enabled.contains(id);
    }

    public boolean toggle(String id) {
        if(id.equals("soul")) {
            if(camera!=null && soulUnavailable==null) camera.toggle();
            return active(id);
        }
        if(id.equals("reply")) queue.clear();
        if(id.equals("carpet")) {
            carpetActive=carpetUnavailable==null && !carpetActive;
            return carpetActive;
        }
        if (!enabled.remove(id)) enabled.add(id);
        return enabled.contains(id);
    }

    public String conflict(String id, String combo) {
        for(var entry:shortcuts.entrySet()) {
            if(!entry.getKey().equals(id) && Chords.same(combo,entry.getValue())) return entry.getKey();
        }
        return null;
    }

    public static Preferences load(Path file) {
        Preferences value = new Preferences();
        if (Files.exists(file)) {
            try {
                Preferences saved = JSON.fromJson(Files.readString(file), Preferences.class);
                if (saved == null || saved.favorites == null || saved.enabled == null || saved.shortcuts == null)
                    throw new IOException("Invalid settings");
                saved.shortcuts.entrySet().removeIf(entry->entry.getValue()==null || entry.getValue().isBlank()
                    || !(ACTIONS.containsKey(entry.getKey()) || entry.getKey().matches("plugin\\.[a-z][a-z0-9-]{0,47}") || "hub".equals(entry.getKey()) || Feature.ALL.stream().anyMatch(f->f.id().equals(entry.getKey()))));
                saved.scale=Math.clamp(saved.scale,75,100);
                saved.reconnectSeconds=Math.clamp(saved.reconnectSeconds,1,300);
                saved.size=Math.clamp(saved.size,0,2);
                value = saved;
            } catch (IOException | RuntimeException ex) {
                value.invalid = true;
            }
        }
        value.file = file;
        if(value.hiddenModules==null) value.hiddenModules=new LinkedHashSet<>();
        if(value.players==null) value.players=new PlayerOptions();
        value.players.normalize();
        if(value.store==null) value.store=new StoreOptions();
        if(value.store.aisleAxis<0 || value.store.aisleAxis>2) value.store.aisleAxis=0;
        value.store.radius=Math.clamp(value.store.radius,1,128);
        value.store.reach=Math.clamp(value.store.reach,1,64);
        value.store.probeLimit=Math.clamp(value.store.probeLimit,2,64);
        value.enabled.remove("carpet");
        value.enabled.remove("soul");
        if(value.crossbow==null) value.enabled.remove("crossbow");
        if(value.reply==null) {
            value.enabled.remove("reply");
            value.reply=ReplyOptions.importRules(file.toAbsolutePath().getParent());
        }
        value.replyOptions().normalize();
        value.crossbowOptions().normalize();
        value.soulOptions().normalize();
        value.carpetOptions();
        boolean freshGhast = value.ghast == null;
        value.ghastOptions();
        boolean freshTrade = value.trade == null;
        value.tradeOptions().normalize();
        boolean freshVault = value.vault == null;
        value.vaultOptions().normalize();
        if (freshGhast) {
            // 旧版 ghast 只是预览占位，首次加载真实配置时默认关闭，避免更新后直接接管飞行。
            value.enabled.remove("ghast");
            value.shortcuts.remove("ghast");
        }
        if (freshTrade) {
            // 旧配置中的 trade 只是预览占位，首次加载真实配置时默认关闭，避免进入游戏立即自动交易。
            value.enabled.remove("trade");
            value.shortcuts.remove("trade");
        }
        if (freshVault) {
            // 旧配置中的 vault 只是预览占位，首次加载真实配置时默认关闭。
            value.enabled.remove("vault");
            value.shortcuts.remove("vault");
        }
        return value;
    }

    public boolean save() {
        if (file == null) return true;
        try {
            Files.createDirectories(file.getParent());
            if (invalid) {
                Files.copy(file, file.resolveSibling(file.getFileName() + ".bad-" + System.currentTimeMillis()));
                invalid = false;
            }
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, JSON.toJson(this));
            Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException ex) {
            return false;
        }
    }
}
