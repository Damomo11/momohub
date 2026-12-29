package dev.momohub.account.runtime;

import static dev.momohub.Texts.t;

import dev.momohub.account.RetryPlan;
import dev.momohub.platform.ScreenCompat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

public final class Reconnect {
    private final Screen screen, parent;
    private final Accounts.Target target;
    private final RetryPlan plan;
    private final Button button;
    private final boolean refreshed;
    private LoginJob job;
    private String message;

    Reconnect(Screen screen, Screen parent, Accounts.Target target, boolean expired, boolean previousRefresh) {
        this.screen = screen;
        this.parent = parent;
        this.target = target;
        refreshed = previousRefresh || expired;
        boolean saved = Accounts.store.find(target.id()) != null;
        plan = new RetryPlan(System.nanoTime(), Accounts.settings.reconnectSeconds, expired, saved, previousRefresh);
        message = saved ? t("ui.session_still_invalid","会话仍无效") : t("ui.account_not_authorized","本账号未授权");
        button = Button.builder(Component.empty(), ignored -> press()).width(200).build();
        label();
    }

    static boolean invalidSession(Component reason) {
        return invalidKey(reason) || RetryPlan.invalidSession(reason.getString());
    }

    private static boolean invalidKey(Component reason) {
        if (reason.getContents() instanceof TranslatableContents text) {
            if (RetryPlan.invalidSession(text.getKey())) return true;
            for (Object arg : text.getArgs()) if (arg instanceof Component nested && invalidKey(nested)) return true;
        }
        return reason.getSiblings().stream().anyMatch(Reconnect::invalidKey);
    }

    public Button button() { return button; }

    public void tick() {
        if (ScreenCompat.current(Minecraft.getInstance()) != screen) return;
        if (plan.startRefresh(System.nanoTime())) {
            job = new LoginJob(screen, target.id(), false, null, error -> {
                job = null;
                message = error == null ? "" : t("ui.refresh_failed","刷新失败");
                if (error != null && error.temporary) plan.networkFailure(System.nanoTime());
                else plan.refreshed(error == null);
                label();
            });
        }
        if (plan.connect(System.nanoTime())) {
            Accounts.retry(parent, target, refreshed);
            return;
        }
        label();
    }

    private void label() {
        int seconds = plan.remaining(System.nanoTime());
        String label = switch (plan.state()) {
            case REFRESHING -> t("ui.signing_in_again_click_to_cancel","正在重新登录 · 点击取消");
            case NETWORK_WAIT -> t("account.retry_in","登录服务不可用 · %s 秒后重试 · 取消",seconds);
            case REAUTHORIZE -> message + t("ui.reconnect_after_authorization"," · 授权后重连");
            case READY -> t("account.reconnect_in","已登录 · %s 秒后重连 · 取消",seconds);
            case COUNTDOWN -> t("account.countdown","%s 秒后自动重连 · 点击取消",seconds);
            case CANCELLED -> t("ui.automatic_reconnect_canceled","已取消自动重连");
            case DONE -> t("ui.reconnecting","正在重连…");
        };
        if (!label.equals(button.getMessage().getString())) button.setMessage(Component.literal(label));
    }

    private void press() {
        if (plan.state() == RetryPlan.State.REAUTHORIZE) {
            ScreenCompat.set(Minecraft.getInstance(), new AccountScreen(screen, target.id(),
                () -> Accounts.retry(parent, target, true)));
        } else cancel();
    }

    public void cancel() {
        if (plan.state() == RetryPlan.State.REAUTHORIZE || plan.state() == RetryPlan.State.DONE) return;
        plan.cancel();
        if (job != null) job.cancel();
        button.active = false;
        label();
    }
}
