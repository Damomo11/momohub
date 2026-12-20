package dev.momohub.trade;

import java.util.ArrayList;
import java.util.List;

/** Player preferences for 自动交易. The MomoHub feature switch enables or disables trading. */
public final class TradeOptions {
    public static final double MAX_RANGE = 32.0;
    public static final int MAX_TRADE_COOLDOWN_TICKS = 1200;
    public static final int MAX_TARGET_COOLDOWN_TICKS = 200;

    public enum DropMode { DISABLED, AFTER_TRADE }

    public String villagerProfession = VillagerProfessionCatalog.ALL_VALUE;
    public double tradeRange = 5.0;
    public int tradeCooldownTicks = 200;
    public int villagerCooldownTicks = 20;
    public DropMode dropMode = DropMode.DISABLED;
    public String dropItems = "";
    public String customProfessions = "";
    public boolean sneak = false;
    public boolean fishingMode = false;
    public boolean debug = false;
    public boolean autoCloseMerchantScreen = true;
    public boolean resumeTradeProgress = false;

    public void normalize() {
        villagerProfession = VillagerProfessionCatalog.normalizeSelection(villagerProfession);
        if (!Double.isFinite(tradeRange)) tradeRange = 5.0;
        tradeRange = Math.clamp(tradeRange, 0.0, MAX_RANGE);
        tradeCooldownTicks = Math.clamp(tradeCooldownTicks, 0, MAX_TRADE_COOLDOWN_TICKS);
        villagerCooldownTicks = Math.clamp(villagerCooldownTicks, 0, MAX_TARGET_COOLDOWN_TICKS);
        if (dropMode == null) dropMode = DropMode.DISABLED;
        if (dropItems == null) dropItems = "";
        if (customProfessions == null) customProfessions = "";
    }

    public static List<String> list(String csv) {
        if (csv == null || csv.isBlank()) return List.of();
        List<String> items = new ArrayList<>();
        for (String part : csv.split("[,，]")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) items.add(trimmed);
        }
        return items;
    }

    public static String csv(List<String> items) {
        return items == null ? "" : String.join(",", items);
    }
}
