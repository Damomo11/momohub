package dev.momohub.trade.runtime;

import dev.momohub.Preferences;
import dev.momohub.trade.TradeOptions;
import dev.momohub.trade.VillagerProfessionCatalog;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** Client-side villager auto trading, ported from autotrade-plus. Driven by the MomoHub switch. */
public final class TradeClient {
    private static Preferences prefs;
    private static boolean wasEnabled;
    private static boolean registered;

    private static int roundCooldown;
    private static int perTargetCooldown;
    private static int currentIndex;
    private static int roundStartTick = -1;
    private static int totalGameTick;
    private static int pendingDropTicks;
    private static int pendingTradeTicks;
    private static int lastCompletedIndex = -1;
    private static TradeContext pendingTrade = TradeContext.empty();
    private static final Map<UUID, Integer> villagerOrderMap = new HashMap<>();
    private static final List<UUID> orderedVillagers = new ArrayList<>();
    private static final ItemScrollerBridge favoriteTrader = new ItemScrollerBridge();
    private static List<Item> cachedDropItems = List.of();
    private static String cachedDropItemsString = "";

    private TradeClient() {}

    public static void configure(Preferences preferences) {
        prefs = preferences;
        wasEnabled = false;
        resetRoundState();
        if (!registered) {
            registered = true;
            ClientTickEvents.START_CLIENT_TICK.register(TradeClient::tick);
        }
    }

    private static boolean enabled() {
        return prefs != null && prefs.active("trade");
    }

    private static TradeOptions options() {
        return prefs.tradeOptions();
    }

    public static void onMerchantOffersUpdated() {
        if (prefs == null) return;
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        if (player == null) return;
        TradeOptions config = options();
        syncEnabledState();
        if (!enabled() || config.fishingMode || shouldPauseForSneaking(config, player)) return;

        ItemScrollerBridge.Result result = favoriteTrader.tryTrade(client, config.autoCloseMerchantScreen);
        if (!result.merchantScreen() || !result.handled()) return;

        if (result.failed()) {
            debug(config, player, Component.translatable("momohub.trade.debug.failed").withStyle(ChatFormatting.RED));
        } else if (result.traded()) {
            pendingDropTicks = 5;
            overlay(client, "momohub.trade.action.traded");
            debug(config, player, Component.translatable("momohub.trade.debug.traded").withStyle(ChatFormatting.GREEN));
        } else {
            overlay(client, "momohub.trade.action.no_favorite");
            debug(config, player, Component.translatable("momohub.trade.debug.no_favorite").withStyle(ChatFormatting.YELLOW));
        }
        completePendingTrade();
    }

    public static void tick(Minecraft client) {
        if (prefs == null) return;
        totalGameTick++;
        LocalPlayer player = client.player;
        MultiPlayerGameMode interaction = client.gameMode;
        syncEnabledState();
        if (player == null || interaction == null) return;

        TradeOptions config = options();
        processPendingDrop(config);

        if (client.screen != null) return;
        if (waitForPendingTrade(config)) return;
        if (!enabled() || shouldPauseForSneaking(config, player)) return;
        if (roundCooldown-- > 0 || perTargetCooldown-- > 0) return;

        if (config.fishingMode) handleFishing(config, player, interaction);
        else handleVillagerTrading(config, player, interaction);
    }

    private static void syncEnabledState() {
        boolean on = enabled();
        if (on == wasEnabled) return;
        wasEnabled = on;
        if (!on && options().resumeTradeProgress) pauseRoundStateForResume();
        else if (!on) resetRoundState();
    }

    private static boolean waitForPendingTrade(TradeOptions config) {
        if (!pendingTrade.isActive()) return false;
        pendingTradeTicks++;
        if (pendingTradeTicks <= Math.max(20, config.villagerCooldownTicks + 20)) return true;
        completePendingTrade();
        perTargetCooldown = 5;
        return true;
    }

    private static void completePendingTrade() {
        lastCompletedIndex = currentIndex;
        advanceCurrentIndex();
        pendingTrade = TradeContext.empty();
        pendingTradeTicks = 0;
    }

    private static boolean shouldPauseForSneaking(TradeOptions config, LocalPlayer player) {
        if (!player.isShiftKeyDown() || !config.sneak) return false;
        if (config.debug) {
            chat(player, Component.translatable(
                "momohub.trade.debug.sneak_paused",
                Component.translatable(config.fishingMode ? "momohub.trade.mode.fishing" : "momohub.trade.mode.trading")
            ).withStyle(ChatFormatting.RED));
        }
        return true;
    }

    private static void chat(LocalPlayer player, Component message) {
        player.sendSystemMessage(message);
    }

    private static void handleVillagerTrading(TradeOptions config, LocalPlayer player, MultiPlayerGameMode interaction) {
        String override=prefs.plugins==null?null:prefs.plugins.tradeEntity();
        List<Entity> visible = nearby(player, Entity.class, config.tradeRange,
            entity -> entity.isAlive() && (override==null
                ? entity instanceof Villager v && isAllowedProfession(v, config)
                : override.equals(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString())));

        for (Entity villager : visible) {
            UUID uuid = villager.getUUID();
            if (!villagerOrderMap.containsKey(uuid)) {
                villagerOrderMap.put(uuid, villagerOrderMap.size());
                orderedVillagers.add(uuid);
                debug(config, player, Component.translatable("momohub.trade.debug.queued", uuid.toString().substring(0, 8)));
            }
        }
        if (orderedVillagers.isEmpty()) return;

        int checked = 0;
        while (checked < orderedVillagers.size()) {
            startRoundIfNeeded(config, player);
            UUID targetUuid = orderedVillagers.get(currentIndex);
            Optional<Entity> target = visible.stream().filter(v -> v.getUUID().equals(targetUuid)).findFirst();
            if (target.isPresent()) {
                tradeWith(config, player, interaction, target.get(), targetUuid);
                return;
            }
            currentIndex = (currentIndex + 1) % orderedVillagers.size();
            checked++;
        }
        perTargetCooldown = 5;
    }

    private static void startRoundIfNeeded(TradeOptions config, LocalPlayer player) {
        if (currentIndex == 0 && roundStartTick == -1) {
            roundStartTick = totalGameTick;
            debug(config, player, Component.translatable("momohub.trade.debug.round_started").withStyle(ChatFormatting.GREEN));
        }
    }

    private static void tradeWith(TradeOptions config, LocalPlayer player, MultiPlayerGameMode interaction,
                                  Entity target, UUID targetUuid) {
        int position = currentIndex + 1;
        int total = orderedVillagers.size();
        pendingTrade = TradeContext.from(target, position, total);
        pendingTradeTicks = 0;
        favoriteTrader.rememberInteractionTarget(targetUuid);
        interact(interaction, player, target);
        debug(config, player, Component.translatable("momohub.trade.debug.trading",
            position, total, targetUuid.toString().substring(0, 8), String.format("%.2f", target.distanceTo(player))
        ).withStyle(ChatFormatting.GREEN));
        perTargetCooldown = config.villagerCooldownTicks;
    }

    private static void interact(MultiPlayerGameMode interaction, LocalPlayer player, Entity target) {
        interaction.interact(player, target, new EntityHitResult(target), InteractionHand.MAIN_HAND);
    }

    private static void advanceCurrentIndex() {
        currentIndex++;
        if (currentIndex >= orderedVillagers.size()) {
            currentIndex = 0;
            roundCooldown = options().tradeCooldownTicks;
            roundStartTick = -1;
        }
    }

    private static void overlay(Minecraft client, String key) {
        client.gui.setOverlayMessage(Component.translatable(key, pendingTrade.professionText(),
            pendingTrade.position(), pendingTrade.total()), false);
    }

    private static void processPendingDrop(TradeOptions config) {
        if (pendingDropTicks <= 0) return;
        pendingDropTicks--;
        if (pendingDropTicks == 0 && enabled() && config.dropMode != TradeOptions.DropMode.DISABLED) {
            for (Item item : dropItems(config.dropItems)) InventoryDropper.keepOnlyOne(item);
        }
    }

    private static List<Item> dropItems(String configured) {
        String current = configured == null ? "" : configured;
        if (current.isBlank()) {
            cachedDropItems = List.of();
            cachedDropItemsString = "";
            return cachedDropItems;
        }
        if (current.equals(cachedDropItemsString)) return cachedDropItems;

        List<Item> items = new ArrayList<>();
        for (String idText : TradeOptions.list(current)) {
            Identifier id = Identifier.tryParse(idText);
            if (id != null && BuiltInRegistries.ITEM.containsKey(id)) {
                Item item = BuiltInRegistries.ITEM.getValue(id);
                if (item != Items.AIR) items.add(item);
            }
        }
        cachedDropItems = items;
        cachedDropItemsString = current;
        return cachedDropItems;
    }

    private static void handleFishing(TradeOptions config, LocalPlayer player, MultiPlayerGameMode interaction) {
        ItemStack held = player.getMainHandItem();
        if (held.getItem() != Items.WATER_BUCKET) {
            perTargetCooldown = 20;
            return;
        }
        AbstractFish nearest = nearby(player, AbstractFish.class, config.tradeRange, fish -> fish.isAlive()).stream()
            .min(Comparator.comparingDouble(fish -> fish.distanceTo(player))).orElse(null);
        if (nearest == null) {
            perTargetCooldown = 10;
            return;
        }
        interact(interaction, player, nearest);
        perTargetCooldown = config.villagerCooldownTicks;
    }

    private static <T extends Entity> List<T> nearby(LocalPlayer player, Class<T> type, double range,
                                                     java.util.function.Predicate<? super T> filter) {
        Vec3 center = new Vec3(player.getX(), player.getY(), player.getZ());
        AABB box = new AABB(center.add(-range, -range, -range), center.add(range, range, range));
        return player.level().getEntitiesOfClass(type, box, entity -> entity.distanceTo(player) <= range && filter.test(entity));
    }

    private static boolean isAllowedProfession(Villager villager, TradeOptions config) {
        Set<String> allowed = VillagerProfessionCatalog.allowedProfessionIds(config.villagerProfession, config.customProfessions);
        if (allowed == null || allowed.isEmpty()) return true;
        Holder<VillagerProfession> profession = villager.getVillagerData().profession();
        Identifier id = BuiltInRegistries.VILLAGER_PROFESSION.getKey(profession.value());
        return id != null && allowed.contains(id.toString());
    }

    private static void resetRoundState() {
        roundCooldown = 0;
        perTargetCooldown = 0;
        currentIndex = 0;
        lastCompletedIndex = -1;
        roundStartTick = -1;
        villagerOrderMap.clear();
        orderedVillagers.clear();
        cachedDropItems = List.of();
        cachedDropItemsString = "";
        pendingDropTicks = 0;
        pendingTradeTicks = 0;
        pendingTrade = TradeContext.empty();
    }

    private static void pauseRoundStateForResume() {
        roundCooldown = 0;
        perTargetCooldown = 0;
        pendingTradeTicks = 0;
        pendingTrade = TradeContext.empty();
        if (orderedVillagers.isEmpty()) {
            currentIndex = 0;
            lastCompletedIndex = -1;
            roundStartTick = -1;
            return;
        }
        int resume = lastCompletedIndex >= 0 ? lastCompletedIndex : currentIndex;
        currentIndex = Math.clamp(resume, 0, orderedVillagers.size() - 1);
        if (currentIndex == 0) roundStartTick = -1;
    }

    private static void debug(TradeOptions config, LocalPlayer player, Component message) {
        if (config.debug) chat(player, message);
    }

    private record TradeContext(UUID targetUuid, String professionId, int position, int total) {
        static TradeContext empty() { return new TradeContext(null, "", 0, 0); }

        static TradeContext from(Entity entity, int position, int total) {
            if(!(entity instanceof Villager villager))
                return new TradeContext(entity.getUUID(),BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString(),position,total);
            Holder<VillagerProfession> profession = villager.getVillagerData().profession();
            Identifier id = BuiltInRegistries.VILLAGER_PROFESSION.getKey(profession.value());
            return new TradeContext(villager.getUUID(), id == null ? "" : id.toString(), position, total);
        }

        boolean isActive() { return targetUuid != null; }

        Component professionText() {
            if (professionId.isBlank()) return Component.translatable("momohub.trade.profession.unknown");
            String name = VillagerProfessionCatalog.chineseName(professionId);
            return name == null ? Component.literal(professionId) : Component.literal(name);
        }
    }
}
