package dev.momohub.vault.runtime;

import dev.momohub.vault.VaultOptions;
import dev.momohub.vault.VaultTrash;
import dev.momohub.vault.VaultKey;
import dev.momohub.vault.VaultStorage;
import java.nio.file.Path;
import org.junit.jupiter.api.io.TempDir;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.VaultBlock;
import net.minecraft.world.level.block.entity.vault.VaultBlockEntity;
import net.minecraft.world.level.block.entity.vault.VaultState;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import java.util.List;
import dev.momohub.TestItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class VaultAutomationTest {
    private static HolderLookup.Provider registries;
    @BeforeAll static void loadItems() {
        registries=TestItems.registries();
    }

    @Test void catalogueContainsOnlyRegisteredItemsAndAllBlockVariants() {
        var ids=VaultTrash.ROOT.ids();
        assertEquals(ids.size(),ids.stream().distinct().count());
        for(String id:ids) {
            if(id.equals("momohub:other_tipped_arrows")) continue;
            assertTrue(BuiltInRegistries.ITEM.containsKey(Identifier.tryParse(id)),id);
        }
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

    @Test void chatAllowsAutomationButManualPauseDoesNot() {
        assertTrue(VaultAutomation.acceptsScreenType(null));
        assertTrue(VaultAutomation.acceptsScreenType(net.minecraft.client.gui.screens.ChatScreen.class));
        assertFalse(VaultAutomation.acceptsScreenType(net.minecraft.client.gui.screens.PauseScreen.class));
        assertFalse(VaultAutomation.acceptsScreenType(net.minecraft.client.gui.screens.inventory.InventoryScreen.class));
    }

    @Test void newLootIsOptInAndOnlyCarrotsCanBeDiscardedFromTheSelectedSlot() {
        var options=new VaultOptions();
        options.autoDrop=true;
        assertFalse(options.automationEnabled());
        options.setTrashItems(List.of("golden_carrot","iron_block","emerald_block","flow_banner_pattern"));
        assertTrue(options.automationEnabled());
        for(var item:List.of(Items.GOLDEN_CARROT,Items.IRON_BLOCK,Items.EMERALD_BLOCK,Items.FLOW_BANNER_PATTERN)) {
            var stack=new ItemStack(item);
            assertTrue(VaultAutomation.canDrop(12,0,stack,options));
            assertEquals(item==Items.GOLDEN_CARROT,VaultAutomation.canDrop(0,0,stack,options));
            assertFalse(VaultAutomation.canDrop(net.minecraft.world.entity.player.Inventory.SLOT_OFFHAND,0,stack,options));
            stack.set(DataComponents.CUSTOM_NAME,Component.literal("keep"));
            assertFalse(VaultAutomation.canDrop(0,0,stack,options));
        }
    }

    @Test void poisonSelectionStillProtectsWindBurstAndOtherArrows() {
        var options=new VaultOptions();
        options.setTrashItems(List.of("minecraft:tipped_arrow","minecraft:enchanted_book"));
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

    @Test void otherPotionArrowsHaveTheirOwnSelection() {
        var options=new VaultOptions();
        options.setTrashItems(List.of("momohub:other_tipped_arrows"));
        var arrow=new ItemStack(Items.TIPPED_ARROW);
        for(var effect:List.of(Potions.SLOWNESS,Potions.LONG_SLOWNESS,Potions.STRONG_SLOWNESS,Potions.HEALING)) {
            arrow.set(DataComponents.POTION_CONTENTS,new PotionContents(effect));
            assertTrue(VaultAutomation.disposable(arrow,options));
        }
        arrow.set(DataComponents.POTION_CONTENTS,new PotionContents(Potions.POISON));
        assertFalse(VaultAutomation.disposable(arrow,options));
        assertFalse(VaultAutomation.disposable(new ItemStack(Items.ARROW),options));
    }

    @Test void threeDifferentEnchantmentsProtectSelectedDiamondGear() {
        var options=new VaultOptions();
        options.setTrashItems(List.of("minecraft:diamond_axe","minecraft:diamond_chestplate","minecraft:iron_axe"));
        var enchantments=registries.lookupOrThrow(Registries.ENCHANTMENT);
        for(var item:List.of(Items.DIAMOND_AXE,Items.DIAMOND_CHESTPLATE)) {
            var stack=new ItemStack(item);
            var enchants=new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
            enchants.set(enchantments.getOrThrow(Enchantments.UNBREAKING),3);
            enchants.set(enchantments.getOrThrow(Enchantments.MENDING),1);
            stack.set(DataComponents.ENCHANTMENTS,enchants.toImmutable());
            assertTrue(VaultAutomation.disposable(stack,options));
            enchants.set(enchantments.getOrThrow(item==Items.DIAMOND_AXE?Enchantments.EFFICIENCY:Enchantments.PROTECTION),4);
            stack.set(DataComponents.ENCHANTMENTS,enchants.toImmutable());
            assertFalse(VaultAutomation.disposable(stack,options));
        }
    }

    @Test void keyDependsOnVaultAndNotTracerItems() {
        assertSame(Items.TRIAL_KEY,VaultAutomation.requiredKey(false));
        assertSame(Items.OMINOUS_TRIAL_KEY,VaultAutomation.requiredKey(true));
    }

    private static VaultClient.Tracked vault(int x,VaultState phase) {
        var state=Blocks.VAULT.defaultBlockState().setValue(VaultBlock.STATE,phase);
        return new VaultClient.Tracked(new VaultBlockEntity(new BlockPos(x,64,0),state),new VaultKey("s","d",x,64,0));
    }

    @Test void inactiveProbeDoesNotBlockOpeningWhenEachVaultActivates() {
        var automation=new VaultAutomation();
        var options=new VaultOptions();
        var eye=new Vec3(0.5,64.5,0.5);
        for(int x=1;x<=4;x++) {
            var inactive=vault(x,VaultState.INACTIVE);
            assertNotNull(automation.candidateHit(inactive,eye,4.5,options));
            automation.attempted(inactive,x);
            assertNull(automation.candidateHit(inactive,eye,4.5,options));
        }
        for(int x=1;x<=4;x++) {
            var active=vault(x,VaultState.ACTIVE);
            automation.updateReach(eye,4.5);
            assertNotNull(automation.candidateHit(active,eye,4.5,options),"Activation after early probe, x="+x);
            automation.attempted(active,5+x);
            assertNull(automation.candidateHit(active,eye,4.5,options));
        }
    }

    @Test void oneMissedActiveUseCanRetryWithoutRepeatingConfirmedOrInactiveUses(@TempDir Path dir) {
        var storage=new VaultStorage(dir.resolve("vaults.json"));
        var automation=new VaultAutomation();
        var options=new VaultOptions();
        var eye=new Vec3(0.5,64.5,0.5);
        var missed=vault(1,VaultState.ACTIVE);
        var success=vault(2,VaultState.ACTIVE);
        var hidden=vault(3,VaultState.INACTIVE);
        storage.exclude(missed.key(),100);
        assertNotNull(automation.candidateHit(missed,eye,4.5,options));
        automation.attempted(missed,10);
        automation.attempted(success,11);
        automation.attempted(hidden,12);
        success.entity().setBlockState(Blocks.VAULT.defaultBlockState().setValue(VaultBlock.STATE,VaultState.UNLOCKING));
        automation.pollConfirmations(17,storage);
        assertTrue(storage.isExcluded(success.key()));
        assertFalse(storage.isExcluded(hidden.key()));
        assertNull(automation.candidateHit(missed,eye,4.5,options));
        automation.pollConfirmations(18,storage);
        assertNotNull(automation.candidateHit(missed,eye,4.5,options));
        automation.attempted(missed,18);
        automation.pollConfirmations(80,storage);
        assertNull(automation.candidateHit(missed,eye,4.5,options));
        assertNull(automation.candidateHit(vault(2,VaultState.ACTIVE),eye,4.5,options));
        assertNull(automation.candidateHit(hidden,eye,4.5,options));
        assertNotNull(automation.candidateHit(vault(3,VaultState.ACTIVE),eye,4.5,options));
    }

    @Test void automaticUseIsIndependentOfRenderingAndResetsOnReentry() {
        var automation=new VaultAutomation();
        var options=new VaultOptions();
        options.renderTracers=false;
        options.excludedMode=VaultOptions.ExcludedMode.HIDE;
        var eye=new Vec3(0.5,64.5,0.5);
        var first=vault(2,VaultState.INACTIVE);
        var second=vault(3,VaultState.ACTIVE);
        assertNotNull(automation.candidateHit(first,eye,4.5,options));
        automation.attempted(first,10);
        for(int i=0;i<80;i++) automation.updateReach(eye,4.5);
        assertNull(automation.candidateHit(vault(2,VaultState.INACTIVE),eye,4.5,options));
        assertNotNull(automation.candidateHit(second,eye,4.5,options));
        automation.attempted(second,11);
        automation.resetNearby(new BlockPos(0,64,0),2);
        assertNotNull(automation.candidateHit(first,eye,4.5,options));
        assertNull(automation.candidateHit(second,eye,4.5,options));
        automation.updateReach(new Vec3(10,64.5,0.5),4.5);
        assertNotNull(automation.candidateHit(second,eye,4.5,options));
        assertNull(automation.candidateHit(vault(1,VaultState.UNLOCKING),eye,4.5,options));
        assertNull(automation.candidateHit(vault(1,VaultState.EJECTING),eye,4.5,options));
        options.kind=VaultOptions.VaultKind.OMINOUS;
        assertNull(automation.candidateHit(first,eye,4.5,options));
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
