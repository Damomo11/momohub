package dev.momohub.vault;

import java.util.Locale;
import java.util.List;
import java.util.regex.Pattern;

/** Player preferences for vault tracking and automation. */
public final class VaultOptions {
    public static final String DEFAULT_TRACER_ITEM = "minecraft:ominous_trial_key";
    public static final List<String> DEFAULT_KEYS=List.of("minecraft:trial_key",DEFAULT_TRACER_ITEM);
    public static final int MIN_RANGE_BLOCKS = 16;
    public static final int MAX_RANGE_BLOCKS = 2048;
    public static final int MAX_PATH_RANGE_BLOCKS = 640;
    public static final int MAX_RESET_RADIUS = 9999;
    public static final int MIN_REFRESH_SECONDS = 60;
    public static final int MAX_REFRESH_SECONDS = 100 * 24 * 3600;
    private static final Pattern ITEM_ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    public enum VaultKind {
        ALL("全部宝库"), OMINOUS("仅不祥宝库"), NORMAL("仅普通宝库");
        public final String label;
        VaultKind(String label) { this.label = label; }
    }

    public enum ExcludedMode {
        HIDE("隐藏"), OTHER_COLOR("使用其他颜色");
        public final String label;
        ExcludedMode(String label) { this.label = label; }
    }

    public enum RefreshScope {
        SERVER_DIMENSION("当前服务器和维度"), SERVER_ALL_DIMENSIONS("当前服务器所有维度"), GLOBAL("全部服务器");
        public final String label;
        RefreshScope(String label) { this.label = label; }
    }

    public enum RefreshMode {
        COOLDOWN("现实时间冷却"), DAILY_RESET("每日重置");
        public final String label;
        RefreshMode(String label) { this.label = label; }
    }

    public VaultKind kind = VaultKind.ALL;
    public int ominousColor = VaultColors.RED;
    public int normalColor = VaultColors.YELLOW;
    public int rangeBlocks = 512;
    public int pathRangeBlocks = 512;
    public int resetRadius = 64;
    public boolean autoOpen, quickShulker, autoDrop;
    public int openRange = 5;
    public List<String> trashItems = List.of();
    public boolean renderTracking = true;
    public boolean renderTracers = true;
    public int tracerColor = VaultColors.GREEN;
    public boolean tracerRequiresItem = false;
    @Deprecated public String tracerItemId; // read only during migration
    public List<String> tracerItems=DEFAULT_KEYS;
    public ExcludedMode excludedMode = ExcludedMode.HIDE;
    public int excludedColor = VaultColors.BLUE;
    public boolean refreshEnabled = false;
    public RefreshScope refreshScope = RefreshScope.SERVER_DIMENSION;
    public RefreshMode refreshMode = RefreshMode.COOLDOWN;
    public int refreshCooldownSeconds = 86400;
    public int dailyResetHour = 0;

    public void normalize() {
        if (kind == null) kind = VaultKind.ALL;
        if (excludedMode == null) excludedMode = ExcludedMode.HIDE;
        if (refreshScope == null) refreshScope = RefreshScope.SERVER_DIMENSION;
        if (refreshMode == null) refreshMode = RefreshMode.COOLDOWN;
        ominousColor = VaultColors.normalize(ominousColor, VaultColors.RED);
        normalColor = VaultColors.normalize(normalColor, VaultColors.YELLOW);
        excludedColor = VaultColors.normalize(excludedColor, VaultColors.BLUE);
        tracerColor = VaultColors.normalize(tracerColor, VaultColors.GREEN);
        rangeBlocks = clampRange(rangeBlocks);
        pathRangeBlocks = Math.clamp(pathRangeBlocks, 1, MAX_PATH_RANGE_BLOCKS);
        resetRadius = Math.clamp(resetRadius, 1, MAX_RESET_RADIUS);
        openRange = Math.clamp(openRange, 1, 64);
        setTrashItems(trashItems == null ? List.of() : trashItems);
        refreshCooldownSeconds = Math.clamp(refreshCooldownSeconds, MIN_REFRESH_SECONDS, MAX_REFRESH_SECONDS);
        dailyResetHour = Math.clamp(dailyResetHour, 0, 23);
        if (tracerItemId!=null) {
            String item=normalizeItemId(tracerItemId);
            tracerItems=item.equals(DEFAULT_TRACER_ITEM)?DEFAULT_KEYS:List.of(item);
            tracerItemId=null;
        }
        setTracerItems(tracerItems==null?DEFAULT_KEYS:tracerItems);
    }

    public void setTracerItems(List<String> items) {
        tracerItems=items.stream().filter(VaultOptions::validItemId).map(VaultOptions::normalizeItemId).distinct().toList();
    }

    public void setTrashItems(List<String> items) {
        trashItems=items.stream().filter(VaultOptions::validItemId).map(VaultOptions::normalizeItemId)
            .filter(VaultTrash.ROOT.ids()::contains).distinct().toList();
    }

    public boolean accepts(boolean ominous) {
        return kind == VaultKind.ALL || (kind == VaultKind.OMINOUS) == ominous;
    }

    public boolean automationEnabled() {
        return autoOpen || (autoDrop && !trashItems.isEmpty());
    }

    public static int clampRange(int blocks) {
        int rounded = Math.round(blocks / 16.0f) * 16;
        return Math.clamp(rounded, MIN_RANGE_BLOCKS, MAX_RANGE_BLOCKS);
    }

    public static int chunkRadius(int rangeBlocks) {
        return Math.max(1, (clampRange(rangeBlocks) + 15) / 16);
    }

    public static String normalizeItemId(String raw) {
        if (raw == null) return DEFAULT_TRACER_ITEM;
        String value = raw.trim().toLowerCase(Locale.ROOT);
        if (value.isEmpty()) return DEFAULT_TRACER_ITEM;
        if (!value.contains(":")) value = "minecraft:" + value;
        return ITEM_ID.matcher(value).matches() ? value : DEFAULT_TRACER_ITEM;
    }

    public static boolean validItemId(String raw) {
        if (raw == null) return false;
        String value = raw.trim().toLowerCase(Locale.ROOT);
        if (value.isEmpty()) return false;
        if (!value.contains(":")) value = "minecraft:" + value;
        return ITEM_ID.matcher(value).matches();
    }
}
