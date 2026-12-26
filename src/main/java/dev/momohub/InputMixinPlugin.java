package dev.momohub;

import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Selects client hooks for the running game version. */
public final class InputMixinPlugin implements IMixinConfigPlugin {
    @Override public List<String> getMixins() {
        var loader = FabricLoader.getInstance();
        String game = loader.getModContainer("minecraft").orElseThrow().getMetadata().getVersion().getFriendlyString();
        return select(game, loader.getEnvironmentType() == EnvType.CLIENT);
    }

    static List<String> select(String game, boolean client) {
        String prefix=VersionAdapter.variant(game);
        return client ? List.of(prefix+"KeyboardMixin",prefix+"CrossbowMixin",prefix+"RefillScreenMixin",
            prefix+"StorePacketMixin",prefix+"StoreChannelMixin",prefix+"StoreWalkInputMixin",
            prefix+"PlayerRendererMixin",prefix+"PlayerHandsMixin",prefix+"BeaconBlockMixin",
            prefix+"BeaconMouseMixin",prefix+"TridentMixin",prefix+"WindowFocusMixin",
            prefix+"AccountSessionMixin",prefix+"AccountButtonMixin",prefix+"ConnectionTargetMixin",
            prefix+"ReconnectMixin") : List.of();
    }

    @Override public void onLoad(String pkg) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public boolean shouldApplyMixin(String target, String mixin) { return true; }
    @Override public void acceptTargets(java.util.Set<String> targets, java.util.Set<String> others) {}
    @Override public void preApply(String name, ClassNode node, String mixin, IMixinInfo info) {}
    @Override public void postApply(String name, ClassNode node, String mixin, IMixinInfo info) {}
}
