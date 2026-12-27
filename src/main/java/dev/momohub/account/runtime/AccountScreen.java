package dev.momohub.account.runtime;

import dev.momohub.platform.ScreenCompat;
import dev.momohub.ui.AccountPanel;
import dev.momohub.ui.HubScreen;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.util.Util;

public final class AccountScreen extends HubScreen implements AccountPanel.Actions {
    private final AccountPanel panel;
    private final Runnable reconnect;
    private LoginJob job;

    AccountScreen(Screen parent, UUID required, Runnable reconnect) {
        super(parent, Accounts.settings, Accounts.updates);
        this.reconnect = reconnect;
        var user = Minecraft.getInstance().getUser();
        panel = new AccountPanel(hub, Accounts.settings, Accounts.store, this,
            user.getProfileId(), user.getName(), required);
    }

    @Override public void login(UUID id, boolean interactive, boolean remember) {
        if (job != null) return;
        job = new LoginJob(this, id, remember, interactive ? panel::deviceCode : null, failure -> {
            job = null;
            if (failure == null && !minecraft.allowsMultiplayer()) {
                ScreenCompat.set(minecraft, new TitleScreen());
            } else if (failure == null && reconnect != null) {
                reconnect.run();
            } else {
                var user = minecraft.getUser();
                panel.completed(user.getProfileId(), user.getName(), failure == null ? null : failure.getMessage());
            }
        });
    }

    @Override public void useOffline(dev.momohub.account.AccountStore.Profile profile) {
        if (job != null || reconnect != null || minecraft.level != null || minecraft.getConnection() != null) return;
        var session = ClientSession.offline(minecraft, profile);
        ((ClientSession.Target) minecraft).momohub$install(session);
        Accounts.offlineUser = session.user();
        panel.completed(profile.id(), profile.name(), null);
    }

    @Override public void cancel() {
        if (job != null) job.cancel();
        job = null;
    }

    @Override public void openBrowser() {
        Util.getPlatform().openUri(java.net.URI.create("https://www.microsoft.com/link"));
    }

    @Override public void copy(String code) { minecraft.keyboardHandler.setClipboard(code); }
    @Override public void close() { super.onClose(); }
    @Override public void removed() {
        cancel();
        super.removed();
    }
}
