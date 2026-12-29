package dev.momohub.ui;

import static dev.momohub.Texts.t;

import dev.momohub.ghast.GhastOptions;
import java.util.List;
import static dev.momohub.ui.ConfigForm.*;

final class GhastForm {
    private GhastForm() {}

    static ConfigForm create(GhastOptions options) {
        return new ConfigForm(List.of(
            new Section(t("ui.controls_2","操控"),List.of(
                new Toggle(t("ui.always_sprint","始终疾跑"),()->options.alwaysSprint,value->options.alwaysSprint=value))),
            new Section(t("ui.display","显示"),List.of(
                new Toggle(t("ui.hide_happy_ghast","隐藏乐魂"),()->options.hideGhast,value->options.hideGhast=value))),
            new Section(t("ui.keys","按键"),List.of(
                new Key(t("ui.enhanced_controls","增强操控"),"ghast")))
        ));
    }
}
