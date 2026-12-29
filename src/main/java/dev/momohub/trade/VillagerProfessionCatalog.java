package dev.momohub.trade;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Built-in villager professions and selection helpers for 自动交易. */
public final class VillagerProfessionCatalog {
    public static final String ALL_VALUE = "all";
    private static final Pattern ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    private static final List<Entry> ENTRIES = List.of(
        new Entry("minecraft:farmer", "minecraft:farmer", "农民", "farmer"),
        new Entry("minecraft:cleric", "minecraft:cleric", "牧师", "cleric"),
        new Entry("minecraft:librarian", "minecraft:librarian", "图书管理员", "librarian"),
        new Entry("minecraft:fletcher", "minecraft:fletcher", "制箭师", "fletcher"),
        new Entry("minecraft:armorer", "minecraft:armorer", "盔甲匠", "armorer"),
        new Entry("minecraft:toolsmith", "minecraft:toolsmith", "工具匠", "toolsmith"),
        new Entry("minecraft:weaponsmith", "minecraft:weaponsmith", "武器匠", "weaponsmith"),
        new Entry("minecraft:fisherman", "minecraft:fisherman", "渔夫", "fisherman"),
        new Entry("minecraft:leatherworker", "minecraft:leatherworker", "皮匠", "leatherworker"),
        new Entry("minecraft:mason", "minecraft:mason", "石匠", "mason"),
        new Entry("minecraft:butcher", "minecraft:butcher", "屠夫", "butcher"),
        new Entry("minecraft:cartographer", "minecraft:cartographer", "制图师", "cartographer"),
        new Entry("minecraft:shepherd", "minecraft:shepherd", "牧羊人", "shepherd"),
        new Entry("minecraft:none", "minecraft:none", "无业", "none"),
        new Entry("minecraft:nitwit", "minecraft:nitwit", "傻子", "nitwit")
    );
    private static final Map<String, Entry> BY_KEY = new HashMap<>();
    private static final Map<String, String> NAMES = new HashMap<>();

    static {
        for (Entry entry : ENTRIES) {
            addAlias(entry.configValue(), entry);
            addAlias(entry.chineseName(), entry);
            addAlias(entry.englishName(), entry);
            addAlias(entry.shortName(), entry);
            addAlias(entry.professionId(), entry);
            NAMES.put(entry.professionId(), entry.chineseName());
        }
    }

    private VillagerProfessionCatalog() {}

    public record Entry(String configValue, String professionId, String chineseName, String shortName) {
        public String englishName() {
            return shortName;
        }
        public String displayName() { return dev.momohub.Texts.t("profession."+shortName,chineseName); }
    }

    public static List<Entry> entries() {
        return ENTRIES;
    }

    public static List<String> labels() {
        return ENTRIES.stream().map(Entry::displayName).toList();
    }

    public static String displayName(String value) {
        Entry entry=BY_KEY.get(canonicalKey(value));
        return entry==null?null:entry.displayName();
    }

    public static String chineseName(String value) {
        if (value == null || value.isBlank()) return null;
        String canonical = canonicalKey(value);
        if (ALL_VALUE.equals(canonical)) return "全部";
        Entry entry = BY_KEY.get(canonical);
        return entry == null ? null : entry.chineseName();
    }

    /** Returns indices into {@link #entries()} for the form editor. All or no selection is empty. */
    public static Set<Integer> builtinSelection(String configValue) {
        Set<Integer> indices = new LinkedHashSet<>();
        for (String value : values(configValue)) {
            String canonical = canonicalKey(value);
            if (ALL_VALUE.equals(canonical)) return Set.of();
            for (int i = 0; i < ENTRIES.size(); i++) {
                if (ENTRIES.get(i).configValue().equals(canonical)) {
                    indices.add(i);
                    break;
                }
            }
        }
        return indices;
    }

    public static String builtinValue(Set<Integer> indices) {
        if (indices == null || indices.isEmpty()) return ALL_VALUE;
        List<String> values = new ArrayList<>();
        for (int i = 0; i < ENTRIES.size(); i++) {
            if (indices.contains(i)) values.add(ENTRIES.get(i).configValue());
        }
        return values.isEmpty() ? ALL_VALUE : String.join(",", values);
    }

    public static String normalizeSelection(String configValue) {
        Set<String> values = new LinkedHashSet<>();
        for (String value : values(configValue)) {
            String canonical = canonicalKey(value);
            Entry entry = BY_KEY.get(canonical);
            values.add(entry == null ? canonical : entry.configValue());
        }
        if (values.isEmpty() || values.contains(ALL_VALUE)) return ALL_VALUE;
        return String.join(",", values);
    }

    public static String normalizeProfessionId(String raw) {
        if (raw == null) return null;
        String value = raw.trim().toLowerCase(Locale.ROOT);
        if (value.isEmpty()) return null;
        if (!value.contains(":")) value = "minecraft:" + value;
        return ID.matcher(value).matches() ? value : null;
    }

    /**
     * Resolves the configured professions to registry IDs.
     * Returns {@code null} when every profession is allowed.
     * Built-in "all" (empty multi-selection) allows everything unless custom IDs are present.
     */
    public static Set<String> allowedProfessionIds(String configValue, String customValue) {
        Set<String> ids = new LinkedHashSet<>();
        for (String value : values(configValue)) {
            String canonical = canonicalKey(value);
            if (ALL_VALUE.equals(canonical)) continue;
            Entry entry = BY_KEY.get(canonical);
            if (entry != null) ids.add(entry.professionId());
            else {
                String id = normalizeProfessionId(canonical);
                if (id != null) ids.add(id);
            }
        }
        for (String value : values(customValue)) {
            String id = normalizeProfessionId(value);
            if (id != null) ids.add(id);
        }
        return ids.isEmpty() ? null : ids;
    }

    private static void addAlias(String value, Entry entry) {
        if (value != null) BY_KEY.put(canonicalKey(value), entry);
    }

    private static String canonicalKey(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private static List<String> values(String value) {
        if (value == null || value.isBlank()) return List.of();
        List<String> values = new ArrayList<>();
        for (String part : value.split("[,，]")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) values.add(trimmed);
        }
        return values;
    }
}
