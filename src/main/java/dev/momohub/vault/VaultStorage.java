package dev.momohub.vault;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Stores right-clicked (opened) vaults and expires them according to 宝库追踪 refresh settings. */
public final class VaultStorage {
    private static final Logger LOG = Logger.getLogger("MomoHub");
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path file;
    private final Map<VaultKey, VaultRecord> records = new HashMap<>();

    public VaultStorage(Path file) {
        this.file = file;
    }

    public void load() {
        records.clear();
        if (!Files.exists(file)) return;
        try {
            StorageFile saved = JSON.fromJson(Files.readString(file), StorageFile.class);
            if (saved == null || saved.records == null) return;
            boolean dropped = false;
            for (VaultRecord record : saved.records) {
                if (record != null && record.server != null && record.dimension != null && record.excluded()) {
                    records.put(record.key(), record);
                } else dropped = true;
            }
            if (dropped) save();
        } catch (IOException | RuntimeException ex) {
            LOG.log(Level.WARNING, "Failed to load vault records", ex);
        }
    }

    public boolean save() {
        try {
            if (file.getParent() != null) Files.createDirectories(file.getParent());
            StorageFile out = new StorageFile();
            out.records = new ArrayList<>(records.values());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, JSON.toJson(out));
            Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException ex) {
            LOG.log(Level.WARNING, "Failed to save vault records", ex);
            return false;
        }
    }

    public void exclude(VaultKey key, long nowMillis) {
        VaultRecord record = records.computeIfAbsent(key, VaultRecord::new);
        record.excludedAtMillis = nowMillis;
        save();
    }

    public boolean isExcluded(VaultKey key) {
        VaultRecord record = records.get(key);
        return record != null && record.excluded();
    }

    public int size() {
        return records.size();
    }

    public Collection<VaultRecord> records() {
        return java.util.Collections.unmodifiableCollection(records.values());
    }

    public boolean applyRefresh(VaultOptions options, String server, String dimension, long nowMillis) {
        return applyRefresh(options, server, dimension, nowMillis, ZoneId.systemDefault());
    }

    public boolean applyRefresh(VaultOptions options, String server, String dimension,
                                long nowMillis, ZoneId zone) {
        if (options == null || !options.refreshEnabled) return false;
        boolean changed = records.values().removeIf(record ->
            record.excluded()
                && refreshApplies(options.refreshScope, record, server, dimension)
                && isExpired(options, record.excludedAtMillis, nowMillis, zone));
        if (changed) save();
        return changed;
    }

    public static boolean refreshApplies(VaultOptions.RefreshScope scope, VaultRecord record,
                                         String server, String dimension) {
        if (scope == null) return false;
        return switch (scope) {
            case SERVER_DIMENSION -> record.server.equals(server) && record.dimension.equals(dimension);
            case SERVER_ALL_DIMENSIONS -> record.server.equals(server);
            case GLOBAL -> true;
        };
    }

    public static boolean isExpired(VaultOptions options, long excludedAtMillis, long nowMillis, ZoneId zone) {
        if (options.refreshMode == VaultOptions.RefreshMode.COOLDOWN) {
            return nowMillis - excludedAtMillis >= options.refreshCooldownSeconds * 1000L;
        }
        LocalDateTime now = LocalDateTime.ofInstant(Instant.ofEpochMilli(nowMillis), zone);
        LocalDateTime excluded = LocalDateTime.ofInstant(Instant.ofEpochMilli(excludedAtMillis), zone);
        LocalDateTime cutoff = now.withHour(options.dailyResetHour).withMinute(0).withSecond(0).withNano(0);
        if (now.isBefore(cutoff)) cutoff = cutoff.minusDays(1);
        return excluded.isBefore(cutoff);
    }

    private static final class StorageFile {
        Collection<VaultRecord> records = java.util.List.of();
    }
}
