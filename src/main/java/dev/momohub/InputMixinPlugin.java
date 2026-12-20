package dev.momohub;

import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Selects input and crossbow hooks for the running game version on the client. */
public final class InputMixinPlugin implements IMixinConfigPlugin {
    @Override public List<String> getMixins() {
        var loader = FabricLoader.getInstance();
        String game = loader.getModContainer("minecraft").orElseThrow().getMetadata().getVersion().getFriendlyString();
        return select(game, loader.getEnvironmentType() == EnvType.CLIENT);
    }

    static List<String> select(String game, boolean client) {
        return client ? List.of(VersionAdapter.variant(game) + "PortalMouseMixin", VersionAdapter.variant(game) + "PortalMiningMixin", VersionAdapter.variant(game) + "PortalPredictionAccess", VersionAdapter.variant(game) + "PortalMiningDelayAccess", VersionAdapter.variant(game) + "KeyboardMixin",VersionAdapter.variant(game) + "CrossbowMixin", VersionAdapter.variant(game) + "RefillScreenMixin") : List.of();
    }

    @Override public void onLoad(String pkg) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public boolean shouldApplyMixin(String target, String mixin) { return true; }
    @Override public void acceptTargets(java.util.Set<String> targets, java.util.Set<String> others) {}
    @Override public void preApply(String name, ClassNode node, String mixin, IMixinInfo info) {}
    @Override public void postApply(String name, ClassNode node, String mixin, IMixinInfo info) {}
}
