package dev.momohub.mixin;

import static dev.momohub.Texts.t;

import dev.momohub.account.runtime.Accounts;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(JoinMultiplayerScreen.class)
abstract class AccountButtonMixin extends Screen implements Accounts.ServerListLayout {
    @Shadow @Final private HeaderAndFooterLayout layout;
    @Shadow @Override protected abstract void repositionElements();
    @Unique private Button momohub$accountButton;
    @Unique private int momohub$extraHeaderHeight;

    protected AccountButtonMixin(Component title) { super(title); }

    @Override
    public void momohub$layoutAccountButton() {
        var widgets = children().stream().filter(AbstractWidget.class::isInstance)
            .map(AbstractWidget.class::cast).toList();
        if (momohub$accountButton == null || !widgets.contains(momohub$accountButton)) {
            momohub$accountButton = addRenderableWidget(Button.builder(Component.literal(t("ui.accounts","账号管理")),
                button -> Accounts.open(this)).size(68, 20).build());
        }
        momohub$accountButton.setPosition(Math.max(4, width - 74), 6);
        AbstractWidget toggle = momohub$tslReconnectToggle(widgets);
        boolean moveToggle = toggle != null && momohub$overlaps(toggle, widgets, momohub$accountButton);
        boolean needsRow = moveToggle || momohub$overlaps(momohub$accountButton, widgets, null);

        int normalHeight = layout.getHeaderHeight() - momohub$extraHeaderHeight;
        momohub$extraHeaderHeight = needsRow ? 24 : 0;
        int newHeight = normalHeight + momohub$extraHeaderHeight;
        if (layout.getHeaderHeight() != newHeight) {
            layout.setHeaderHeight(newHeight);
            repositionElements();
        }
        if (!needsRow) return;

        int y = normalHeight + 1;
        momohub$accountButton.setY(y);
        if (moveToggle) {
            int available = Math.max(1, width - 84);
            toggle.setWidth(Math.min(toggle.getWidth(), available));
            toggle.setPosition(Math.max(4, momohub$accountButton.getX() - toggle.getWidth() - 6), y);
        }
    }

    @Unique
    private AbstractWidget momohub$tslReconnectToggle(List<AbstractWidget> widgets) {
        if (!FabricLoader.getInstance().isModLoaded("flight_console")) return null;
        var toggles = widgets.stream()
            .filter(w -> w instanceof Button && w.getMessage().getString().startsWith("自动重连："))
            .toList();
        if (toggles.isEmpty()) return null;
        // TSLHub appends a new toggle on each init, even when the old widgets survive resize.
        for (int i = 0; i < toggles.size() - 1; i++) removeWidget(toggles.get(i));
        return toggles.getLast();
    }

    @Unique
    private static boolean momohub$overlaps(AbstractWidget candidate, List<AbstractWidget> widgets, AbstractWidget ignore) {
        var bounds = candidate.getRectangle();
        return widgets.stream().anyMatch(w -> w != candidate && w != ignore && w.visible
            && bounds.overlaps(w.getRectangle()));
    }
}
