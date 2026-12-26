package dev.momohub;

import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.Bootstrap;

/** Bootstrap components once, regardless of which inventory test runs first. */
public final class TestItems {
    private TestItems() {}

    private static final HolderLookup.Provider registries;
    static {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        registries=VanillaRegistries.createLookup();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(registries)
            .forEach(components->components.apply());
    }

    public static HolderLookup.Provider registries() { return registries; }
}
