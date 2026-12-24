package dev.momohub.vault.runtime;

import dev.momohub.vault.VaultOptions;
import dev.momohub.vault.VaultTrash;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class VaultAutomationTest {
    private static HolderLookup.Provider registries;
    @BeforeAll static void loadItems() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        registries=VanillaRegistries.createLookup();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(registries)
            .forEach(components->components.apply());
    }

    @Test void catalogueContainsOnlyRegisteredItemsAndAllBlockVariants() {
        var ids=VaultTrash.ROOT.ids();
        assertEquals(ids.size(),ids.stream().distinct().count());
        for(String id:ids) assertTrue(BuiltInRegistries.ITEM.containsKey(Identifier.tryParse(id)),id);
        assertFalse(ids.contains("minecraft:heavy_core"));
        assertFalse(ids.contains("minecraft:trial_key"));
        var blocks=VaultTrash.ROOT.children().getLast();
        assertEquals(14,blocks.children().getFirst().ids().size());
        var copper=blocks.children().getLast();
        assertEquals(9,copper.children().size());
        for(var family:copper.children()) assertEquals(8,family.ids().size());
        assertTrue(ids.contains("minecraft:waxed_weathered_cut_copper_stairs"));
        assertTrue(ids.contains("minecraft:oxidized_copper"));
    }

    @Test void allSelectedStillProtectsWindBurstAndOtherArrows() {
        var options=new VaultOptions();
        options.setTrashItems(VaultTrash.ROOT.ids());
        var book=new ItemStack(Items.ENCHANTED_BOOK);
        var enchantments=registries.lookupOrThrow(Registries.ENCHANTMENT);
        var stored=new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        stored.set(enchantments.getOrThrow(Enchantments.MENDING),1);
        book.set(DataComponents.STORED_ENCHANTMENTS,stored.toImmutable());
        assertTrue(VaultAutomation.disposable(book,options));
        stored.set(enchantments.getOrThrow(Enchantments.WIND_BURST),1);
        book.set(DataComponents.STORED_ENCHANTMENTS,stored.toImmutable());
        assertFalse(VaultAutomation.disposable(book,options));
        var arrow=new ItemStack(Items.TIPPED_ARROW);
        arrow.set(DataComponents.POTION_CONTENTS,new PotionContents(Potions.HEALING));
        assertFalse(VaultAutomation.disposable(arrow,options));
        for(var poison:List.of(Potions.POISON,Potions.LONG_POISON,Potions.STRONG_POISON)) {
            arrow.set(DataComponents.POTION_CONTENTS,new PotionContents(poison));
            assertTrue(VaultAutomation.disposable(arrow,options));
        }
    }

    @Test void keyDependsOnVaultAndNotTracerItems() {
        assertSame(Items.TRIAL_KEY,VaultAutomation.requiredKey(false));
        assertSame(Items.OMINOUS_TRIAL_KEY,VaultAutomation.requiredKey(true));
    }

    @Test void hitTargetsVaultFaceDirectlyAndStopsAtReach() {
        var pos=new BlockPos(-12,64,15);
        var eye=new Vec3(-11.5,64.5,10.5);
        var hit=VaultAutomation.vaultHit(eye,pos,4.5);
        assertNotNull(hit);
        assertEquals(pos,hit.getBlockPos());
        assertEquals(Direction.NORTH,hit.getDirection());
        assertEquals(new Vec3(-11.5,64.5,15),hit.getLocation());
        assertNull(VaultAutomation.vaultHit(eye,pos,4.49));
    }

    @Test void onlyMatchingUnprotectedStacksAreDiscarded() {
        var o=new VaultOptions();
        var stack=new ItemStack(Items.BONE,15);
        assertFalse(VaultAutomation.disposable(stack,o));
        o.trashItems=List.of("minecraft:bone","minecraft:trial_key","minecraft:ominous_trial_key","minecraft:shulker_box");
        assertTrue(VaultAutomation.disposable(stack,o));
        stack.set(DataComponents.CUSTOM_NAME,Component.literal("keep"));
        assertFalse(VaultAutomation.disposable(stack,o));
        assertFalse(VaultAutomation.disposable(new ItemStack(Items.DIAMOND),o));
        assertFalse(VaultAutomation.disposable(new ItemStack(Items.TRIAL_KEY),o));
        assertFalse(VaultAutomation.disposable(new ItemStack(Items.OMINOUS_TRIAL_KEY),o));
        assertFalse(VaultAutomation.disposable(new ItemStack(Items.SHULKER_BOX),o));
    }

    @Test void containerMustMatchRequestedBoxIncludingCountsAndEmptySlots() {
        var box=new ItemStack(Items.SHULKER_BOX);
        var key=new ItemStack(Items.OMINOUS_TRIAL_KEY,3);
        box.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(List.of(ItemStack.EMPTY,key)));
        assertTrue(VaultRefill.matchesBox(box,i->i==1?key.copy():ItemStack.EMPTY));
        assertFalse(VaultRefill.matchesBox(box,i->i==1?key.copyWithCount(2):ItemStack.EMPTY));
        assertFalse(VaultRefill.matchesBox(box,i->i==1 || i==26?key:ItemStack.EMPTY));
        assertFalse(VaultRefill.matchesBox(box,i->i==0?key:ItemStack.EMPTY));
    }
}
