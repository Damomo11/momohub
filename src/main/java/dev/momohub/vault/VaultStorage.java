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
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ScheduledFuture;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Stores right-clicked (opened) vaults and expires them according to 宝库追踪 refresh settings. */
public final class VaultStorage implements AutoCloseable {
    private static final Logger LOG = Logger.getLogger("MomoHub");
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path file;
    private final Map<VaultKey, VaultRecord> records = new HashMap<>();

    private final ScheduledExecutorService writer;
    private final Object writeLock;
    private ScheduledFuture<?> scheduled;
    private boolean dirty, closed;

    public VaultStorage(Path file) {
        this(file,null);
    }

    private VaultStorage(Path file,ScheduledExecutorService writer) {
        this.file=file;
        this.writer=writer;
        // Synchronous callers already hold this monitor while changing the records.
        writeLock=writer==null?this:new Object();
    }

    public static VaultStorage deferred(Path file) {
        return new VaultStorage(file,Executors.newSingleThreadScheduledExecutor(
            Thread.ofPlatform().daemon().name("MomoHub vault saves").factory()));
    }

    /** Old records have no owner. Each player starts with a private snapshot, never writing the shared file. */
    public static VaultStorage forPlayer(Path configDir,java.util.UUID playerId) {
        Path file=configDir.resolve("momohub-vaults").resolve(playerId+".json");
        var storage=deferred(file);
        storage.load(Files.notExists(file)?configDir.resolve("momohub-vaults.json"):file);
        return storage;
    }

    public void load() { load(file); }

    private synchronized void load(Path source) {
        records.clear();
        if (!Files.exists(source)) return;
        try {
            StorageFile saved = JSON.fromJson(Files.readString(source), StorageFile.class);
            if (saved == null || saved.records == null) return;
            boolean dropped = false;
            for (VaultRecord record : saved.records) {
                if (record != null && record.server != null && record.dimension != null && record.excluded()) {
                    records.put(record.key(), record);
                } else dropped = true;
            }
            if (dropped || !source.equals(file)) changed();
        } catch (IOException | RuntimeException ex) {
            LOG.log(Level.WARNING, "Failed to load vault records", ex);
        }
    }

    // Coalesce bursts without postponing a write indefinitely during continuous play.
    private void changed() {
        dirty=true;
        if(writer==null) { save(); return; }
        if(scheduled!=null || closed) return;
        scheduled=writer.schedule(()->{
            synchronized(this) { scheduled=null; }
            write(false);
        },500,TimeUnit.MILLISECONDS);
    }

    public boolean save() { return write(true); }

    private boolean write(boolean force) {
        synchronized(writeLock) {
            StorageFile out=new StorageFile();
            synchronized(this) {
                if(!dirty && !force) return true;
                // Records are replaced, never mutated after publication.
                out.records=new ArrayList<>(records.values());
                dirty=false;
            }
            if(persist(out)) return true;
            synchronized(this) { dirty=true; }
            return false;
        }
    }

    @Override public void close() {
        if(writer==null) return;
        synchronized(this) {
            if(closed) return;
            closed=true;
            if(scheduled!=null) scheduled.cancel(false);
        }
        // Let an in-flight snapshot finish before flushing newer changes.
        writer.close();
        write(false);
    }

    private boolean persist(StorageFile out) {
        try {
            if (file.getParent() != null) Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, JSON.toJson(out));
            Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException ex) {
            LOG.log(Level.WARNING, "Failed to save vault records", ex);
            return false;
        }
    }

    public synchronized void exclude(VaultKey key, long nowMillis) {
        VaultRecord record = new VaultRecord(key);
        record.excludedAtMillis = nowMillis;
        records.put(key,record);
        changed();
    }

    public boolean isExcluded(VaultKey key) {
        VaultRecord record = records.get(key);
        return record != null && record.excluded();
    }

    public synchronized int resetNearby(String server,String dimension,int x,int y,int z,int radius) {
        int range=Math.clamp(radius,1,VaultOptions.MAX_RESET_RADIUS);
        int before=records.size();
        records.keySet().removeIf(key->key.server().equals(server) && key.dimension().equals(dimension)
            && VaultGeometry.inRange(key,x,y,z,range));
        int count=before-records.size();
        if(count>0) changed();
        return count;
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

    public synchronized boolean applyRefresh(VaultOptions options, String server, String dimension,
                                long nowMillis, ZoneId zone) {
        if (options == null || !options.refreshEnabled) return false;
        boolean changed = records.values().removeIf(record ->
            record.excluded()
                && refreshApplies(options.refreshScope, record, server, dimension)
                && isExpired(options, record.excludedAtMillis, nowMillis, zone));
        if (changed) changed();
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
