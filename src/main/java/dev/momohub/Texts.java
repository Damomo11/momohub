package dev.momohub;

import java.util.Locale;
import java.util.function.BiFunction;

/** Bridges the platform's current language table to the shared menu. */
public final class Texts {
    private static volatile BiFunction<String, String, String> lookup = (key, fallback) -> fallback;

    private Texts() {}

    public static void use(BiFunction<String, String, String> lookup) {
        Texts.lookup = lookup;
    }

    public static String t(String key, String fallback, Object... arguments) {
        String text = game("momohub." + key, fallback);
        return arguments.length == 0 ? text : String.format(Locale.ROOT, text, arguments);
    }

    public static String game(String key, String fallback) {
        return lookup.apply(key, fallback);
    }
}
