package dev.momohub;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Choose installed targets at launch. The individual hooks check the live switch. */
public final class ShulkerMixinPlugin implements IMixinConfigPlugin {
    @Override public List<String> getMixins() {
        var loader=FabricLoader.getInstance();
        String game=loader.getModContainer("minecraft").orElseThrow().getMetadata().getVersion().getFriendlyString();
        return select(game,loader::isModLoaded);
    }

    static List<String> select(String game,Predicate<String> installed) {
        String prefix=VersionAdapter.variant(game);
        var hooks=new ArrayList<String>();
        if(installed.test("itemscroller")) hooks.add(prefix+"ItemScrollerMixin");
        if(installed.test("inventoryprofilesnext") || installed.test("ipn")) hooks.add(prefix+"ItemTypeMixin");
        if(installed.test("tweakeroo")) hooks.add(prefix+"TweakerooMixin");
        return hooks;
    }

    @Override public void onLoad(String pkg) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public boolean shouldApplyMixin(String target,String mixin) { return true; }
    @Override public void acceptTargets(Set<String> targets,Set<String> others) {}
    @Override public void preApply(String name,ClassNode node,String mixin,IMixinInfo info) {}
    @Override public void postApply(String name,ClassNode node,String mixin,IMixinInfo info) {}
}
