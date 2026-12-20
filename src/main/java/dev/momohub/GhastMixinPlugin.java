package dev.momohub;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Selects 乐魂控制加强 hooks for the running game version and side. */
public final class GhastMixinPlugin implements IMixinConfigPlugin {
    @Override public List<String> getMixins() {
        var loader = FabricLoader.getInstance();
        String game = loader.getModContainer("minecraft").orElseThrow().getMetadata().getVersion().getFriendlyString();
        return select(game, loader.getEnvironmentType() == EnvType.CLIENT);
    }

    static List<String> select(String game, boolean client) {
        String prefix = VersionAdapter.variant(game);
        var hooks = new ArrayList<String>();
        hooks.add(prefix + "VehicleMixin");
        if (client) {
            hooks.add(prefix + "GhastMixin");
            hooks.add(prefix + "LocalInputMixin");
            hooks.add(prefix + "JumpMixin");
            hooks.add(prefix + "ScreenMixin");
            hooks.add(prefix + "PassengerSyncMixin");
            hooks.add(prefix + "SeatAccess");
            hooks.add(prefix + "GhastStateMixin");
            hooks.add(prefix + "GhastRendererMixin");
            hooks.add(prefix + "DispatcherMixin");
        }
        return hooks;
    }

    @Override public void onLoad(String pkg) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public boolean shouldApplyMixin(String target, String mixin) { return true; }
    @Override public void acceptTargets(java.util.Set<String> targets, java.util.Set<String> others) {}
    @Override public void preApply(String name, ClassNode node, String mixin, IMixinInfo info) {}
    @Override public void postApply(String name, ClassNode node, String mixin, IMixinInfo info) {}
}
