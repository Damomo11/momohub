package dev.momohub.vault;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class VaultStorageTest {
    @TempDir Path dir;

    private static long millis(int year, int month, int day, int hour, int minute, ZoneId zone) {
        return ZonedDateTime.of(year, month, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli();
    }

    @Test void excludesAndPersistsPerServerAndDimension() {
        Path file = dir.resolve("momohub-vaults.json");
        var storage = new VaultStorage(file);
        storage.load();
        var key = new VaultKey("mc.example.com", "minecraft:overworld", 1, 2, 3);
        storage.exclude(key, 1000L);
        assertTrue(storage.isExcluded(key));
        assertFalse(storage.isExcluded(new VaultKey("other", "minecraft:overworld", 1, 2, 3)));
        assertEquals(1, storage.size());
        assertTrue(Files.exists(file));

        var reloaded = new VaultStorage(file);
        reloaded.load();
        assertTrue(reloaded.isExcluded(key));
        assertEquals(1, reloaded.size());
    }

    @Test void refreshHonorsScopeAndCooldown() {
        var zone = ZoneId.of("UTC");
        var options = new VaultOptions();
        options.refreshEnabled = true;
        options.refreshMode = VaultOptions.RefreshMode.COOLDOWN;
        options.refreshCooldownSeconds = 600;
        var a = new VaultKey("s1", "d1", 0, 0, 0);
        var b = new VaultKey("s1", "d2", 0, 0, 0);
        var c = new VaultKey("s2", "d1", 0, 0, 0);
        long base = millis(2026, 1, 1, 12, 0, zone);

        var storage = new VaultStorage(dir.resolve("a.json"));
        storage.exclude(a, base);
        storage.exclude(b, base);
        storage.exclude(c, base);
        assertFalse(storage.applyRefresh(options, "s1", "d1", base + 599_999L, zone));
        assertTrue(storage.isExcluded(a));
        // expired at exactly cooldown; only the matching server+dimension entry is removed
        assertTrue(storage.applyRefresh(options, "s1", "d1", base + 600_000L, zone));
        assertFalse(storage.isExcluded(a));
        assertTrue(storage.isExcluded(b));
        assertTrue(storage.isExcluded(c));

        options.refreshScope = VaultOptions.RefreshScope.SERVER_ALL_DIMENSIONS;
        storage.exclude(a, base);
        assertTrue(storage.applyRefresh(options, "s1", "d1", base + 600_000L, zone));
        assertFalse(storage.isExcluded(a));
        assertFalse(storage.isExcluded(b));
        assertTrue(storage.isExcluded(c));

        options.refreshScope = VaultOptions.RefreshScope.GLOBAL;
        storage.exclude(a, base);
        storage.exclude(b, base);
        assertTrue(storage.applyRefresh(options, "s1", "d1", base + 600_000L, zone));
        assertEquals(0, storage.size());
    }

    @Test void refreshDisabledLeavesRecordsAlone() {
        var storage = new VaultStorage(dir.resolve("off.json"));
        var key = new VaultKey("s", "d", 0, 0, 0);
        storage.exclude(key, 0L + 1000L);
        var options = new VaultOptions();
        assertFalse(storage.applyRefresh(options, "s", "d", 9_999_999_999L, ZoneId.of("UTC")));
        assertTrue(storage.isExcluded(key));
    }

    @Test void localWorldIdentityIsStableAndDoesNotReuseAmbiguousRecords() {
        String a=VaultKey.localWorld(dir.resolve("A"));
        assertEquals(a,VaultKey.localWorld(dir.resolve("A/./")));
        assertNotEquals("singleplayer",a);
        assertNotEquals(a,VaultKey.localWorld(dir.resolve("B")));
        assertNotEquals(a,VaultKey.localWorld(dir.resolve("other/A")));
    }

    @Test void deferredWritesFlushLatestStateAndKeepLegacyRecords() {
        var file=dir.resolve("async.json");
        var old=new VaultKey("singleplayer","overworld",10,20,30);
        var first=new VaultStorage(file);
        first.exclude(old,100);
        var a=new VaultKey("local:A","overworld",10,20,30);
        var b=new VaultKey("local:B","overworld",10,20,30);
        try(var storage=VaultStorage.deferred(file)) {
            storage.load();
            assertFalse(storage.isExcluded(a));
            for(int i=1;i<=200;i++) storage.exclude(a,i);
            storage.exclude(b,1);
            var config=new VaultOptions();
            config.refreshEnabled=true;
            config.refreshCooldownSeconds=60;
            storage.applyRefresh(config,"local:B","overworld",60002);
        }
        var reload=new VaultStorage(file);
        reload.load();
        assertTrue(reload.isExcluded(old));
        assertTrue(reload.isExcluded(a));
        assertFalse(reload.isExcluded(b));
        assertEquals(200,reload.records().stream().filter(r->r.key().equals(a)).findFirst().orElseThrow().excludedAtMillis);
    }

    @Test void dailyResetExpiresRecordsBeforeCutoff() {
        var zone = ZoneId.of("Asia/Shanghai");
        var options = new VaultOptions();
        options.refreshEnabled = true;
        options.refreshMode = VaultOptions.RefreshMode.DAILY_RESET;
        options.dailyResetHour = 4;
        long now = millis(2026, 2, 2, 10, 0, zone);
        long beforeCutoff = millis(2026, 2, 2, 3, 59, zone);
        long afterCutoff = millis(2026, 2, 2, 4, 1, zone);
        assertTrue(VaultStorage.isExpired(options, beforeCutoff, now, zone));
        assertFalse(VaultStorage.isExpired(options, afterCutoff, now, zone));
        // At 02:00 the latest cutoff is 04:00 of the previous day.
        long earlyMorning = millis(2026, 2, 2, 2, 0, zone);
        assertTrue(VaultStorage.isExpired(options, millis(2026, 2, 1, 3, 0, zone), earlyMorning, zone));
        assertFalse(VaultStorage.isExpired(options, millis(2026, 2, 1, 5, 0, zone), earlyMorning, zone));
    }

    @Test void refreshScopeHelper() {
        var record = new VaultRecord(new VaultKey("s", "d", 1, 2, 3));
        assertTrue(VaultStorage.refreshApplies(VaultOptions.RefreshScope.SERVER_DIMENSION, record, "s", "d"));
        assertFalse(VaultStorage.refreshApplies(VaultOptions.RefreshScope.SERVER_DIMENSION, record, "s", "other"));
        assertTrue(VaultStorage.refreshApplies(VaultOptions.RefreshScope.SERVER_ALL_DIMENSIONS, record, "s", "other"));
        assertFalse(VaultStorage.refreshApplies(VaultOptions.RefreshScope.SERVER_ALL_DIMENSIONS, record, "t", "d"));
        assertTrue(VaultStorage.refreshApplies(VaultOptions.RefreshScope.GLOBAL, record, "t", "other"));
        assertFalse(VaultStorage.refreshApplies(null, record, "s", "d"));
    }

    @Test void backgroundSavePublishesACompleteFileBeforeShutdown() throws Exception {
        var file=dir.resolve("background.json");
        var key=new VaultKey("local:test","overworld",1,2,3);
        try(var storage=VaultStorage.deferred(file)) {
            storage.exclude(key,123);
            long deadline=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
            while(!java.nio.file.Files.exists(file) && System.nanoTime()<deadline) Thread.sleep(20);
            var loaded=new VaultStorage(file);
            loaded.load();
            assertTrue(loaded.isExcluded(key));
        }
    }
}
