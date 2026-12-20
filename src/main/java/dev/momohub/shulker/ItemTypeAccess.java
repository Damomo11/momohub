package dev.momohub.shulker;

import net.minecraft.core.component.DataComponentMap;
import net.minecraft.world.item.Item;

public interface ItemTypeAccess {
    Item momohub$item();
    DataComponentMap momohub$components();
}
