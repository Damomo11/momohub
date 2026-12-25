package dev.momohub.ui;

import dev.momohub.players.PlayerOptions;
import dev.momohub.players.PlayerOptions.Detail;
import dev.momohub.players.PlayerOptions.Slot;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import static dev.momohub.ui.ConfigForm.*;

final class PlayerForm {
    private PlayerForm() {}

    static ConfigForm create(PlayerOptions options) {
        return new ConfigForm(List.of(
            new Section("外观", List.of(
                new Toggle("隐藏头顶 ID", () -> options.hideId, value -> options.hideId = value),
                selection("隐藏装备与物品", Slot.class, List.of("头盔", "胸甲", "护腿", "靴子", "副手物品", "主手物品"),
                    () -> options.hidden, value -> options.hidden = value),
                new Toggle("显示头顶信息", () -> options.showInfo, value -> options.showInfo = value),
                new Numeric("头顶信息大小", "%", PlayerOptions.MIN_LABEL_SCALE, PlayerOptions.MAX_LABEL_SCALE, 1, true,
                    () -> options.labelScale, value -> options.labelScale = value),
                new Numeric("背景透明度", "%", 0, 100, 1, true,
                    () -> options.backgroundTransparency, value -> options.backgroundTransparency = value))),
            new Section("头顶信息", List.of(
                new Choice("显示范围", List.of("仅准星指向", "显示全部"),
                    () -> options.showAll ? 1 : 0, value -> options.showAll = value == 1),
                new MultiChoice("状态栏", List.of("生命", "延迟", "游戏模式", "距离"),
                    () -> selectedStats(options), indices -> {
                        for (int i = 0; i < STATS.size(); i++) options.setDetail(STATS.get(i), indices.contains(i));
                    }),
                new Toggle("护甲图标与附魔", () -> options.details.contains(Detail.ARMOR),
                    value -> options.setDetail(Detail.ARMOR, value)),
                new Toggle("手持图标与附魔", () -> options.details.contains(Detail.HANDS),
                    value -> options.setDetail(Detail.HANDS, value)))),
            new Section("按键", List.of(new Key("玩家显示开关", "players")))
        ));
    }

    private static final List<Detail> STATS = List.of(Detail.HEALTH, Detail.LATENCY, Detail.MODE, Detail.DISTANCE);

    private static Set<Integer> selectedStats(PlayerOptions options) {
        return options.details.stream().map(STATS::indexOf).filter(i -> i >= 0).collect(Collectors.toSet());
    }

    // The menu uses indices, while the config stores stable enum names.
    private static <E extends Enum<E>> MultiChoice selection(String label, Class<E> type, List<String> labels,
                                                              Supplier<Set<E>> get, Consumer<Set<E>> set) {
        E[] values = type.getEnumConstants();
        return new MultiChoice(label, labels,
            () -> get.get().stream().map(Enum::ordinal).collect(Collectors.toSet()),
            indices -> {
                var result = EnumSet.noneOf(type);
                for (int index : indices) result.add(values[index]);
                set.accept(result);
            });
    }
}
