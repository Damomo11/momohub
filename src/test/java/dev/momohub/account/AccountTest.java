package dev.momohub.account;

import dev.momohub.Preferences;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class AccountTest {
    @TempDir Path folder;
    private static final long SECOND = 1_000_000_000L;

    @Test void defaultsAndLimitsSurviveOldSettings() throws Exception {
        var config = folder.resolve("momohub.json");
        Files.writeString(config, "{}");
        var prefs = Preferences.load(config);
        assertTrue(prefs.autoReconnect);
        assertEquals(10, prefs.reconnectSeconds);
        prefs.autoReconnect = false;
        prefs.reconnectSeconds = -10;
        assertTrue(prefs.save());
        assertFalse(Preferences.load(config).autoReconnect);
        assertEquals(1, Preferences.load(config).reconnectSeconds);
    }

    @Test void delayIsRealTimeAndOneShot() {
        var plan = new RetryPlan(0, 10, false, false, false);
        assertEquals(10, plan.remaining(0));
        assertEquals(1, plan.remaining(10 * SECOND - 1));
        assertFalse(plan.startRefresh(0));
        assertFalse(plan.connect(10 * SECOND - 1));
        assertTrue(plan.connect(10 * SECOND));
        assertFalse(plan.connect(11 * SECOND));
    }

    @Test void bothRefreshAndDelayMustComplete() {
        for (long finished : new long[]{SECOND, 15 * SECOND}) {
            var plan = new RetryPlan(0, 10, true, true, false);
            assertTrue(plan.startRefresh(0));
            assertFalse(plan.startRefresh(0));
            assertFalse(plan.connect(finished));
            plan.refreshed(true);
            if (finished < 10 * SECOND) assertFalse(plan.connect(finished));
            assertTrue(plan.connect(Math.max(finished, 10 * SECOND)));
        }
    }

    @Test void cancelledRefreshCannotReconnect() {
        for (boolean expired : new boolean[]{true, false}) {
            var plan = new RetryPlan(0, 10, expired, true, false);
            plan.startRefresh(0);
            plan.cancel();
            plan.refreshed(true);
            assertFalse(plan.connect(60 * SECOND));
            assertEquals(RetryPlan.State.CANCELLED, plan.state());
        }
    }

    @Test void missingRevokedOrRepeatedRejectionStopsRetry() {
        for (var plan : new RetryPlan[]{
                new RetryPlan(0, 10, true, false, false),
                new RetryPlan(0, 10, true, true, true),
                new RetryPlan(0, 10, true, true, false)}) {
            if (plan.startRefresh(0)) plan.refreshed(false);
            assertEquals(RetryPlan.State.REAUTHORIZE, plan.state());
            assertFalse(plan.connect(10 * SECOND));
        }
    }

    @Test void networkOutageRetriesSilentlyWithDelay() {
        var plan = new RetryPlan(0, 10, true, true, false);
        assertTrue(plan.startRefresh(0));
        plan.networkFailure(2 * SECOND);
        assertFalse(plan.startRefresh(10 * SECOND));
        assertFalse(plan.connect(12 * SECOND));
        assertTrue(plan.startRefresh(12 * SECOND));
        plan.refreshed(true);
        assertTrue(plan.connect(12 * SECOND));
    }

    @Test void detectsInvalidSessionKeysAndMessages() {
        for (String reason : new String[]{"disconnect.loginFailedInfo.invalidSession", "无效的会话",
                "会话失效", "Invalid session", "invalid_session", "HTTP 401", "status: 401",
                "Failed to retrieve profile key"}) assertTrue(RetryPlan.invalidSession(reason), reason);
        assertFalse(RetryPlan.invalidSession("Connection timed out"));
        assertFalse(RetryPlan.invalidSession("Authentication servers are down"));
    }

    @Test void refreshNeverSwitchesToADifferentProfile() throws Exception {
        UUID original = UUID.randomUUID();
        MicrosoftLogin.verify(original, original);
        assertThrows(MicrosoftLogin.Failure.class, () -> MicrosoftLogin.verify(original, UUID.randomUUID()));
        assertFalse(new MicrosoftLogin.Session(original, "test", "sensitive").toString().contains("sensitive"));
    }

    @Test void protectedStorageRotatesAndDeletes() throws Exception {
        var store = new AccountStore(folder);
        UUID id = UUID.randomUUID();
        store.save(id, "Tester", "first-test-grant", true);
        assertEquals("first-test-grant", store.grant(id));
        store.save(id, "Renamed", "replacement-test-grant", true);
        assertEquals(1, store.list().size());
        if (System.getProperty("os.name").startsWith("Windows")) {
            assertTrue(store.find(id).persisted());
            try (var files = Files.list(folder)) {
                var paths = files.toList();
                assertEquals(2, paths.size());
                for (Path path : paths) {
                    assertFalse(path.toString().contains(id.toString()));
                    String bytes = new String(Files.readAllBytes(path), java.nio.charset.StandardCharsets.ISO_8859_1);
                    assertFalse(bytes.contains("test-grant"));
                    assertFalse(bytes.contains("Renamed"));
                    assertFalse(bytes.contains(id.toString()));
                }
            }
            store = new AccountStore(folder);
        } else assertFalse(store.find(id).persisted());
        assertEquals("Renamed", store.find(id).name());
        assertEquals("replacement-test-grant", store.grant(id));
        assertTrue(store.remove(id));
        assertNull(store.find(id));
        assertTrue(new AccountStore(folder).list().isEmpty());
    }

    @Test void migratesLegacyRecordAndCanForgetDiskCopy() throws Exception {
        org.junit.jupiter.api.Assumptions.assumeTrue(new AccountStore(folder).supportsSaving());
        UUID id=UUID.randomUUID();
        Path old=folder.resolve(id+".json");
        var encrypted=com.sun.jna.platform.win32.Crypt32Util.cryptProtectData(
            "old-fixture".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        Files.writeString(old, """
            {"name":"LegacyPlayer","protectedGrant":"%s"}
            """.formatted(java.util.Base64.getEncoder().encodeToString(encrypted)));
        var store=new AccountStore(folder);
        assertFalse(store.readError());
        assertFalse(Files.exists(old));
        assertEquals("old-fixture",new AccountStore(folder).grant(id));
        assertTrue(store.sessionOnly(id));
        assertEquals("old-fixture",store.grant(id));
        assertFalse(store.find(id).persisted());
        assertTrue(new AccountStore(folder).list().isEmpty());
    }

    @Test void damagedFileIsIsolatedAndNotRewritten() throws Exception {
        org.junit.jupiter.api.Assumptions.assumeTrue(new AccountStore(folder).supportsSaving());
        UUID id=UUID.randomUUID();
        new AccountStore(folder).save(id,"Good","fixture",true);
        Path damaged=folder.resolve("broken.mha");
        Files.writeString(damaged,"broken");
        var store=new AccountStore(folder);
        assertTrue(store.readError());
        assertEquals("fixture",store.grant(id));
        assertEquals("broken",Files.readString(damaged));
    }
}
