package dev.momohub.ui;

import dev.momohub.ghast.GhastOptions;
import java.util.List;
import static dev.momohub.ui.ConfigForm.*;

final class GhastForm {
    private GhastForm() {}

    static ConfigForm create(GhastOptions options) {
        return new ConfigForm(List.of(
            new Section("操控",List.of(
                new Toggle("始终疾跑",()->options.alwaysSprint,value->options.alwaysSprint=value))),
            new Section("显示",List.of(
                new Toggle("隐藏乐魂",()->options.hideGhast,value->options.hideGhast=value))),
            new Section("按键",List.of(
                new Key("增强操控","ghast")))
        ));
    }
}
