package dev.momohub.trade;

import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TradeOptionsTest {
    @Test void defaultsMatchAutotradePlus() {
        var options = new TradeOptions();
        assertEquals("all", options.villagerProfession);
        assertEquals(5.0, options.tradeRange);
        assertEquals(200, options.tradeCooldownTicks);
        assertEquals(20, options.villagerCooldownTicks);
        assertEquals(TradeOptions.DropMode.DISABLED, options.dropMode);
        assertEquals("", options.dropItems);
        assertEquals("", options.customProfessions);
        assertFalse(options.sneak);
        assertFalse(options.fishingMode);
        assertFalse(options.debug);
        assertTrue(options.autoCloseMerchantScreen);
        assertFalse(options.resumeTradeProgress);
    }

    @Test void normalizeClampsAndRepairsValues() {
        var options = new TradeOptions();
        options.villagerProfession = "Librarian，农民";
        options.tradeRange = Double.NaN;
        options.tradeCooldownTicks = -5;
        options.villagerCooldownTicks = 9999;
        options.dropMode = null;
        options.dropItems = null;
        options.customProfessions = null;
        options.normalize();
        assertEquals("minecraft:librarian,minecraft:farmer", options.villagerProfession);
        assertEquals(5.0, options.tradeRange);
        assertEquals(0, options.tradeCooldownTicks);
        assertEquals(TradeOptions.MAX_TARGET_COOLDOWN_TICKS, options.villagerCooldownTicks);
        assertEquals(TradeOptions.DropMode.DISABLED, options.dropMode);
        assertEquals("", options.dropItems);
        assertEquals("", options.customProfessions);
        options.tradeRange = 999;
        options.tradeCooldownTicks = 99999;
        options.normalize();
        assertEquals(TradeOptions.MAX_RANGE, options.tradeRange);
        assertEquals(TradeOptions.MAX_TRADE_COOLDOWN_TICKS, options.tradeCooldownTicks);
    }

    @Test void parsesAndWritesCsvLists() {
        assertEquals(java.util.List.of("minecraft:emerald", "minecraft:paper"), TradeOptions.list(" minecraft:emerald， minecraft:paper , "));
        assertEquals("", TradeOptions.csv(null));
        assertEquals("a,b", TradeOptions.csv(java.util.List.of("a", "b")));
    }

    @Test void catalogNormalizesAndResolvesProfessions() {
        assertEquals("all", VillagerProfessionCatalog.normalizeSelection(""));
        assertEquals("all", VillagerProfessionCatalog.normalizeSelection("all,minecraft:farmer"));
        assertEquals("minecraft:farmer,minecraft:librarian",
            VillagerProfessionCatalog.normalizeSelection("Farmer, 图书管理员"));
        assertEquals("全部", VillagerProfessionCatalog.chineseName("all"));
        assertEquals("图书管理员", VillagerProfessionCatalog.chineseName("minecraft:librarian"));
        assertNull(VillagerProfessionCatalog.chineseName("mod:custom"));
        assertNull(VillagerProfessionCatalog.allowedProfessionIds("all", ""));
        assertNull(VillagerProfessionCatalog.allowedProfessionIds("", ""));
        assertEquals(Set.of("minecraft:farmer", "mod:custom"),
            VillagerProfessionCatalog.allowedProfessionIds("minecraft:farmer", "mod:custom，Bad Id"));
        assertEquals(Set.of("minecraft:librarian"), VillagerProfessionCatalog.allowedProfessionIds("librarian", ""));
        assertEquals("minecraft:custom", VillagerProfessionCatalog.normalizeProfessionId(" Custom "));
        assertNull(VillagerProfessionCatalog.normalizeProfessionId("not valid!"));
    }

    @Test void catalogFormSelectionMapsToCsv() {
        assertTrue(VillagerProfessionCatalog.builtinSelection("all").isEmpty());
        assertTrue(VillagerProfessionCatalog.builtinSelection("").isEmpty());
        assertEquals(Set.of(0, 2), VillagerProfessionCatalog.builtinSelection("minecraft:farmer,minecraft:librarian"));
        assertEquals("all", VillagerProfessionCatalog.builtinValue(Set.of()));
        assertEquals("minecraft:farmer,minecraft:librarian", VillagerProfessionCatalog.builtinValue(Set.of(2, 0)));
        assertEquals(15, VillagerProfessionCatalog.entries().size());
        assertEquals(15, VillagerProfessionCatalog.labels().size());
    }
}
