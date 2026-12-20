package dev.momohub.camera.mixin;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * Selects version-specific mixins for Minecraft 26.1, 26.2, and 26.3 in a single universal jar.
 */
public class SoulOutPlusMixinPlugin implements IMixinConfigPlugin {
    private boolean hasLevelExtractor;
    private boolean hasItemActivation;
    private boolean hasMiniHud;

    @Override
    public void onLoad(String mixinPackage) {
        ClassLoader loader = SoulOutPlusMixinPlugin.class.getClassLoader();
        this.hasLevelExtractor = loader != null
                && loader.getResource("net/minecraft/client/renderer/extract/LevelExtractor.class") != null;
        this.hasItemActivation = loader != null
                && loader.getResource("net/minecraft/client/player/ItemActivation.class") != null;
        this.hasMiniHud = loader != null
                && loader.getResource("fi/dy/masa/minihud/network/ServuxEntitiesHandler.class") != null;
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        String simpleName = mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1);
        return switch (simpleName) {
            case "MixinLevelRenderer261", "MixinLevelRenderBody261", "MixinGui261", "MixinScreenEffect261" ->
                    !this.hasLevelExtractor;
            case "MixinLevelExtractor", "MixinLevelRenderBody", "MixinGuiCameraPlayer" ->
                    this.hasLevelExtractor;
            case "MixinGameRendererHand", "MixinHandStability" -> !this.hasItemActivation;
            case "MixinScreenEffectRenderer" -> this.hasLevelExtractor && !this.hasItemActivation;
            case "MixinGameRendererHand263", "MixinScreenEffect263", "MixinHandStability263" -> this.hasItemActivation;
            case "MixinMiniHudEntitiesHandler" -> this.hasMiniHud;
            default -> true;
        };
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
