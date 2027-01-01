package dev.momohub;

import net.fabricmc.loader.api.*;

public final class VersionAdapter implements LanguageAdapter {
    public static String prefix(String game) {
        return "dev.momohub." + variant(game);
    }

    static String variant(String game) {
        return switch(game) {
            case "1.21.11" -> "legacy.";
            case "26.4", "26.4.1" -> "v264.";
            default -> game.startsWith("26.3") ? "v263." : game.startsWith("26.2") ? "v262." : "";
        };
    }

    @Override public <T> T create(ModContainer mod,String name,Class<T> type) throws LanguageAdapterException {
        String game=FabricLoader.getInstance().getModContainer("minecraft").orElseThrow().getMetadata().getVersion().getFriendlyString();
        return LanguageAdapter.getDefault().create(mod,prefix(game)+name,type);
    }
}
