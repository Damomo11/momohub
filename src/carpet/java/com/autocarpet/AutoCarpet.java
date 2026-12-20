package com.autocarpet;

public final class AutoCarpet {
    private static final AutoCarpet INSTANCE = new AutoCarpet();
    public final ConfigManager config = new ConfigManager();

    public static AutoCarpet get() { return INSTANCE; }
}
