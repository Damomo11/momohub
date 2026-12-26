package dev.momohub.account;

import java.util.Locale;
import java.util.concurrent.TimeUnit;

/** One disconnect screen owns one plan. A second session rejection requires user action. */
public final class RetryPlan {
    public enum State { COUNTDOWN, REFRESHING, NETWORK_WAIT, READY, CANCELLED, REAUTHORIZE, DONE }
    private final long delay;
    private long deadline;
    private final boolean expired;
    private State state;

    public RetryPlan(long now, int seconds, boolean expired, boolean saved, boolean alreadyRefreshed) {
        delay = TimeUnit.SECONDS.toNanos(Math.clamp(seconds, 1, 300));
        deadline = now + delay;
        this.expired = expired;
        state = expired && (!saved || alreadyRefreshed) ? State.REAUTHORIZE : State.COUNTDOWN;
    }

    public static boolean invalidSession(String reason) {
        String s = reason.toLowerCase(Locale.ROOT);
        return s.contains("invalid session") || s.contains("invalid_session") || s.contains("invalidsession")
            || s.contains("status: 401") || s.contains("http 401") || s.contains("failed to retrieve profile key")
            || s.contains("无效会话") || s.contains("无效的会话") || s.contains("会话失效")
            || s.contains("会话已过期") || s.contains("会话过期") || s.contains("session expired");
    }

    public State state() { return state; }
    public int remaining(long now) { return (int)Math.ceil(Math.max(0L, deadline - now) / 1e9); }
    public void cancel() { state = State.CANCELLED; }
    public void networkFailure(long now) {
        if (state != State.REFRESHING) return;
        state = State.NETWORK_WAIT;
        deadline = now + delay;
    }
    public boolean startRefresh(long now) {
        if (state == State.NETWORK_WAIT && remaining(now) == 0) state = State.COUNTDOWN;
        if (!expired || state != State.COUNTDOWN) return false;
        state = State.REFRESHING;
        return true;
    }
    public void refreshed(boolean success) {
        if (state == State.REFRESHING) state = success ? State.READY : State.REAUTHORIZE;
    }
    public boolean connect(long now) {
        if (remaining(now) > 0 || !(state == State.READY || (!expired && state == State.COUNTDOWN))) return false;
        state = State.DONE;
        return true;
    }
}
