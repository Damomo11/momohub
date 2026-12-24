package dev.momohub.vault;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class VaultOptionsTest {
    @Test void defaultsMatchOminousVaultTrack() {
        var options = new VaultOptions();
        assertEquals(VaultOptions.VaultKind.ALL, options.kind);
        assertTrue(options.accepts(true));
        assertTrue(options.accepts(false));
        assertEquals(VaultColors.RED, options.ominousColor);
        assertEquals(VaultColors.YELLOW, options.normalColor);
        assertEquals(512, options.rangeBlocks);
        assertTrue(options.renderTracers);
        assertEquals(VaultColors.GREEN, options.tracerColor);
        assertFalse(options.tracerRequiresItem);
        assertEquals(java.util.List.of("minecraft:trial_key","minecraft:ominous_trial_key"), options.tracerItems);
        assertEquals(VaultOptions.ExcludedMode.HIDE, options.excludedMode);
        assertEquals(VaultColors.BLUE, options.excludedColor);
        assertFalse(options.refreshEnabled);
        assertEquals(VaultOptions.RefreshScope.SERVER_DIMENSION, options.refreshScope);
        assertEquals(VaultOptions.RefreshMode.COOLDOWN, options.refreshMode);
        assertEquals(86400, options.refreshCooldownSeconds);
        assertEquals(0, options.dailyResetHour);
    }

    @Test void automationDefaultsAndTrashFilterProtectKeys() {
        var o=new VaultOptions();
        assertFalse(o.autoOpen || o.quickShulker || o.autoDrop);
        assertTrue(o.trashItems.isEmpty());
        o.openRange=99;
        o.trashItems=java.util.List.of(" Bone ", "minecraft:bone", "bad id", "trial_key", "ominous_trial_key");
        o.normalize();
        assertEquals(64,o.openRange);
        assertEquals(java.util.List.of("minecraft:bone"),o.trashItems);
        o.openRange=0;
        o.trashItems=null;
        o.normalize();
        assertEquals(1,o.openRange);
        assertTrue(o.trashItems.isEmpty());
    }

    @Test void hundredDayCooldownUsesLongMilliseconds() {
        var o=new VaultOptions();
        o.refreshCooldownSeconds=Integer.MAX_VALUE;
        o.normalize();
        assertEquals(8_640_000,o.refreshCooldownSeconds);
        var zone=java.time.ZoneOffset.UTC;
        assertFalse(VaultStorage.isExpired(o,1,8_640_000_000L,zone));
        assertTrue(VaultStorage.isExpired(o,1,8_640_000_001L,zone));
    }

    @Test void kindFiltersOminousAndNormalVaults() {
        var options = new VaultOptions();
        options.kind = VaultOptions.VaultKind.OMINOUS;
        assertTrue(options.accepts(true));
        assertFalse(options.accepts(false));
        options.kind = VaultOptions.VaultKind.NORMAL;
        assertFalse(options.accepts(true));
        assertTrue(options.accepts(false));
    }

    @Test void normalizeClampsRangeSecondsHourAndColors() {
        var options = new VaultOptions();
        options.kind = null;
        options.excludedMode = null;
        options.refreshScope = null;
        options.refreshMode = null;
        options.ominousColor = 0x123456;
        options.normalColor = 0xABCDEF;
        options.tracerColor = 0x00FF80;
        options.excludedColor = 0x123456;
        options.rangeBlocks = 5;
        options.refreshCooldownSeconds = 0;
        options.dailyResetHour = 99;
        options.tracerItemId = "Bad Id!";
        options.normalize();
        assertEquals(VaultOptions.VaultKind.ALL, options.kind);
        assertEquals(VaultOptions.ExcludedMode.HIDE, options.excludedMode);
        assertEquals(VaultOptions.RefreshScope.SERVER_DIMENSION, options.refreshScope);
        assertEquals(VaultOptions.RefreshMode.COOLDOWN, options.refreshMode);
        assertEquals(VaultColors.RED, options.ominousColor);
        assertEquals(VaultColors.YELLOW, options.normalColor);
        assertEquals(VaultColors.GREEN, options.tracerColor);
        assertEquals(VaultColors.BLUE, options.excludedColor);
        assertEquals(16, options.rangeBlocks);
        assertEquals(60, options.refreshCooldownSeconds);
        assertEquals(23, options.dailyResetHour);
        assertEquals(VaultOptions.DEFAULT_KEYS, options.tracerItems);
        options.rangeBlocks = 500;
        options.refreshCooldownSeconds = Integer.MAX_VALUE;
        options.normalize();
        assertEquals(496, options.rangeBlocks);
        assertEquals(VaultOptions.MAX_REFRESH_SECONDS, options.refreshCooldownSeconds);
        options.rangeBlocks = 510;
        options.normalize();
        assertEquals(512, options.rangeBlocks);
    }

    @Test void rangeSnapsToChunksAndComputesChunkRadius() {
        assertEquals(16, VaultOptions.clampRange(1));
        assertEquals(32, VaultOptions.clampRange(24));
        assertEquals(128, VaultOptions.clampRange(128));
        assertEquals(2048, VaultOptions.clampRange(9999));
        assertEquals(1, VaultOptions.chunkRadius(8));
        assertEquals(8, VaultOptions.chunkRadius(128));
        assertEquals(32, VaultOptions.chunkRadius(512));
    }

    @Test void tracerItemIdNormalizesLikeAutotradeItemIds() {
        assertEquals("minecraft:ominous_trial_key", VaultOptions.normalizeItemId(null));
        assertEquals("minecraft:ominous_trial_key", VaultOptions.normalizeItemId(" "));
        assertEquals("minecraft:trial_key", VaultOptions.normalizeItemId("Trial_Key"));
        assertEquals("mod:custom_item", VaultOptions.normalizeItemId(" mod:custom_item "));
        assertEquals(VaultOptions.DEFAULT_TRACER_ITEM, VaultOptions.normalizeItemId("not valid!"));
        assertFalse(VaultOptions.validItemId("bad id"));
        assertTrue(VaultOptions.validItemId("minecraft:trial_key"));
    }

    @Test void colorsMatchUpstreamPalette() {
        assertEquals(0xFF3C3C, VaultColors.RED);
        assertEquals(0xFFD84A, VaultColors.YELLOW);
        assertEquals(0x00FF80, VaultColors.GREEN);
        assertEquals(0x40A0FF, VaultColors.BLUE);
        assertEquals(9, VaultColors.LABELS.length);
        assertEquals(0, VaultColors.index(0xFF3C3C));
        assertEquals(VaultColors.RED, VaultColors.rgb(VaultColors.index(VaultColors.RED)));
        assertEquals(VaultColors.RED, VaultColors.normalize(0x101010, VaultColors.RED));
        assertEquals(0xFF00FF80, VaultColors.opaque(VaultColors.GREEN));
    }

    @Test void geometryCornerMappingAndClipping() {
        assertEquals(9.985, VaultGeometry.cornerX(0, 10, 0.015), 1e-6);
        assertEquals(11.015, VaultGeometry.cornerX(1, 10, 0.015), 1e-6);
        assertEquals(4.985, VaultGeometry.cornerY(0, 5, 0.015), 1e-6);
        assertEquals(6.015, VaultGeometry.cornerY(2, 5, 0.015), 1e-6);
        assertEquals(4.985, VaultGeometry.cornerZ(0, 5, 0.015), 1e-6);
        assertEquals(6.015, VaultGeometry.cornerZ(4, 5, 0.015), 1e-6);
        assertEquals(12, VaultGeometry.BOX_EDGES.length);
        assertTrue(VaultGeometry.inRange(new VaultKey("s", "d", 3, 4, 0), 0, 0, 0, 5));
        assertFalse(VaultGeometry.inRange(new VaultKey("s", "d", 6, 0, 0), 0, 0, 0, 5));
        assertArrayEquals(new float[] {0, 0, 10, 10}, VaultGeometry.clip(-5, -5, 10, 10, 0, 0, 10, 10));
        assertNull(VaultGeometry.clip(-5, -5, -1, -1, 0, 0, 10, 10));
    }
}
