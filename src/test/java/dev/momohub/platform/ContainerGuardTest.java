package dev.momohub.platform;

import java.util.List;
import dev.momohub.TestItems;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.core.component.DataComponents;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ContainerGuardTest {
    @BeforeAll static void loadItems() {
        TestItems.registries();
    }
    @Test void noUnverifiedLiteralMenusEvenWhenTheyLookLikeBarrels() {
        var title=Component.translatable("container.barrel");
        assertTrue(ContainerGuard.barrelTitle(title,null));
        assertFalse(ContainerGuard.barrelTitle(Component.literal("Barrel"),null));
        assertFalse(ContainerGuard.barrelTitle(Component.translatable("container.chest"),null));
        assertFalse(ContainerGuard.barrelTitle(title.copy().append("Shop"),null));
        assertTrue(ContainerGuard.barrelTitle(Component.literal("我的仓库"),Component.literal("我的仓库")));
        assertFalse(ContainerGuard.barrelTitle(Component.literal("其他"),Component.literal("我的仓库")));
    }

    @Test void oneMatchingItemCountDoesNotAuthorizeAnUnrelatedBox() {
        var box=new ItemStack(Items.BLUE_SHULKER_BOX);
        var arrow=new ItemStack(Items.ARROW,8);
        box.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(List.of(arrow)));
        assertTrue(ContainerGuard.matchesBox(box,i->i==0?arrow.copy():ItemStack.EMPTY));
        assertFalse(ContainerGuard.matchesBox(box,i->i==1?arrow:ItemStack.EMPTY));
        assertFalse(ContainerGuard.matchesBox(box,i->i==0?arrow:i==15?new ItemStack(Items.PAPER):ItemStack.EMPTY));
    }
}
