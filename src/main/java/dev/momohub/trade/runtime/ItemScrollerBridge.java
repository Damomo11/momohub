package dev.momohub.trade.runtime;

import java.lang.reflect.Method;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.world.inventory.MerchantMenu;

/** Calls Item Scroller's favorite trade actions by reflection so Item Scroller stays optional. */
public final class ItemScrollerBridge {
    private int handledContainerId = -1;
    private boolean warned;

    public void rememberInteractionTarget(UUID villagerUuid) {
        try {
            Class<?> storage = Class.forName("fi.dy.masa.itemscroller.villager.VillagerDataStorage");
            Object instance = storage.getMethod("getInstance").invoke(null);
            storage.getMethod("setLastInteractedUUID", UUID.class).invoke(instance, villagerUuid);
        } catch (ReflectiveOperationException | LinkageError error) {
            warn(error);
        }
    }

    public Result tryTrade(Minecraft client, boolean closeScreen) {
        if (client.player == null || !(client.screen instanceof MerchantScreen screen)) {
            handledContainerId = -1;
            return Result.NOT_MERCHANT;
        }
        MerchantMenu menu = screen.getMenu();
        if (menu.containerId == handledContainerId) return Result.ALREADY_HANDLED;

        handledContainerId = menu.containerId;
        try {
            boolean hasFavorites = hasFavoriteTrades(menu);
            if (hasFavorites) tradeFavorites();
            if (closeScreen) client.player.closeContainer();
            return hasFavorites ? Result.TRADED : Result.NO_FAVORITE;
        } catch (ReflectiveOperationException | LinkageError error) {
            warn(error);
            return Result.FAILED;
        }
    }

    private boolean hasFavoriteTrades(MerchantMenu menu) throws ReflectiveOperationException {
        Class<?> storage = Class.forName("fi.dy.masa.itemscroller.villager.VillagerDataStorage");
        Object instance = storage.getMethod("getInstance").invoke(null);
        Object favoriteData = storage.getMethod("getFavoritesForCurrentVillager", MerchantMenu.class).invoke(instance, menu);
        Object favorites = favoriteData.getClass().getMethod("favorites").invoke(favoriteData);
        return !(Boolean) favorites.getClass().getMethod("isEmpty").invoke(favorites);
    }

    private void tradeFavorites() throws ReflectiveOperationException {
        Class<?> utils = Class.forName("fi.dy.masa.itemscroller.util.InventoryUtils");
        utils.getMethod("villagerTradeEverythingPossibleWithAllFavoritedTrades").invoke(null);
    }

    private void warn(Throwable error) {
        if (warned) return;
        warned = true;
        error.printStackTrace();
    }

    public enum Result {
        NOT_MERCHANT(false, false, false),
        ALREADY_HANDLED(true, true, false),
        TRADED(true, true, false),
        NO_FAVORITE(true, true, false),
        FAILED(true, true, true);

        private final boolean merchantScreen;
        private final boolean handled;
        private final boolean failed;

        Result(boolean merchantScreen, boolean handled, boolean failed) {
            this.merchantScreen = merchantScreen;
            this.handled = handled;
            this.failed = failed;
        }

        public boolean merchantScreen() { return merchantScreen; }
        public boolean handled() { return handled; }
        public boolean traded() { return this == TRADED; }
        public boolean failed() { return failed; }
    }
}
