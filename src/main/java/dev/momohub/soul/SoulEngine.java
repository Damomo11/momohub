package dev.momohub.soul;

public interface SoulEngine {
    void configure(SoulOptions options, Runnable save);
    boolean active();
    void toggle();
    void input(boolean snap, boolean home, boolean walk);
    void disconnect();
}
