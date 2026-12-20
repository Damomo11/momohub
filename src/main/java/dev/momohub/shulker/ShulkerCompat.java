package dev.momohub.shulker;

import dev.momohub.Feature;
import dev.momohub.MomoHub;
import java.util.Objects;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ShulkerBoxBlock;

/** AxShulker Compat's default policy. Never edit stacks or nested container contents. */
public final class ShulkerCompat {
    private ShulkerCompat() {}

    public static boolean active(Item item) {
        return MomoHub.enabled(Feature.SHULKER) && item instanceof BlockItem block
            && block.getBlock() instanceof ShulkerBoxBlock;
    }

    public static boolean match(ItemStack a,ItemStack b) {
        return a!=null && b!=null && !a.isEmpty() && !b.isEmpty()
            && a.getItem()==b.getItem() && active(a.getItem())
            && sameComponents(a.getComponents(),b.getComponents());
    }

    public static boolean sameComponents(DataComponentMap a,DataComponentMap b) {
        if(a==b) return true;
        if(a==null || b==null) return false;
        if(a.size()-(a.has(DataComponents.CUSTOM_DATA)?1:0)
            !=b.size()-(b.has(DataComponents.CUSTOM_DATA)?1:0)) return false;
        for(var key:a.keySet()) {
            if(key!=DataComponents.CUSTOM_DATA && !Objects.equals(a.get(key),b.get(key))) return false;
        }
        return true;
    }

    public static int componentsHash(DataComponentMap map) {
        if(map==null) return 0;
        int hash=0;
        // Map entries may be visited in a different order for equal IPN keys.
        for(var key:map.keySet()) {
            if(key!=DataComponents.CUSTOM_DATA) hash+=key.hashCode() ^ Objects.hashCode(map.get(key));
        }
        return hash;
    }
}
