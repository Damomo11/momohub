package net.minecraft.client.gui;

import net.minecraft.client.DeltaTracker;
import net.minecraft.world.entity.player.Player;

public class Gui {
    public enum ContextualInfo {
        EMPTY
    }

    private Player getCameraPlayer() {
        return null;
    }

    private void extractItemHotbar(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
    }

    private void extractSelectedItemName(GuiGraphicsExtractor graphics) {
    }

    private void extractPlayerHealth(GuiGraphicsExtractor graphics) {
    }

    private void extractVehicleHealth(GuiGraphicsExtractor graphics) {
    }

    private ContextualInfo nextContextualInfoState() {
        return ContextualInfo.EMPTY;
    }
}
