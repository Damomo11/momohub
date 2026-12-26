package dev.momohub.ui;

import dev.momohub.vault.VaultColors;
import dev.momohub.vault.VaultOptions;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import static dev.momohub.ui.ConfigForm.*;

final class VaultForm {
    private VaultForm() {}

    static ConfigForm create(VaultOptions options,Runnable calculatePath,Runnable clearPath,Runnable resetNearby) {
        return new ConfigForm(List.of(
            new Section("显示",List.of(
                new Choice("追踪宝库",kindLabels(),()->options.kind.ordinal(),
                    index->options.kind=VaultOptions.VaultKind.values()[index]),
                color("不祥宝库颜色",()->options.ominousColor,value->options.ominousColor=value),
                color("普通宝库颜色",()->options.normalColor,value->options.normalColor=value),
                new Numeric("追踪范围","格",VaultOptions.MIN_RANGE_BLOCKS,VaultOptions.MAX_RANGE_BLOCKS,1,true,
                    ()->VaultOptions.clampRange(options.rangeBlocks),
                    value->options.rangeBlocks=VaultOptions.clampRange(value)),
                new Toggle("显示追踪标记和路线",()->options.renderTracking,value->options.renderTracking=value))),
            new Section("追踪线",List.of(
                new Toggle("显示追踪线",()->options.renderTracers,value->options.renderTracers=value),
                color("追踪线颜色",()->options.tracerColor,value->options.tracerColor=value),
                new Toggle("仅手持指定物品时显示",()->options.tracerRequiresItem,
                    value->options.tracerRequiresItem=value),
                new TextList("手持物品",()->options.tracerItems,options::setTracerItems,
                    value->VaultOptions.validItemId(value)?null:"请输入有效的物品 ID"))),
            new Section("已开启",List.of(
                new Choice("已开启宝库",excludedLabels(),()->options.excludedMode.ordinal(),
                    index->options.excludedMode=VaultOptions.ExcludedMode.values()[index]),
                color("已开启颜色",()->options.excludedColor,value->options.excludedColor=value),
                new Numeric("重置附近宝库冷却 · 半径（仅本号）","格",1,VaultOptions.MAX_RESET_RADIUS,1,false,
                    ()->options.resetRadius,value->options.resetRadius=value,new Action("立即重置",resetNearby)))),
            new Section("刷新",List.of(
                new Toggle("启用定时刷新",()->options.refreshEnabled,value->options.refreshEnabled=value),
                new Choice("刷新范围",scopeLabels(),()->options.refreshScope.ordinal(),
                    index->options.refreshScope=VaultOptions.RefreshScope.values()[index]),
                new Choice("刷新方式",modeLabels(),()->options.refreshMode.ordinal(),
                    index->options.refreshMode=VaultOptions.RefreshMode.values()[index]),
                new Numeric("冷却时间（最长 100 天）","秒",VaultOptions.MIN_REFRESH_SECONDS,VaultOptions.MAX_REFRESH_SECONDS,1,false,
                    ()->options.refreshCooldownSeconds,value->options.refreshCooldownSeconds=value),
                new Numeric("每日重置时刻","时",0,23,1,false,
                    ()->options.dailyResetHour,value->options.dailyResetHour=value))),
            new Section("自动化",List.of(
                new Toggle("自动开宝库",()->options.autoOpen,v->options.autoOpen=v),
                new Numeric("操作范围","格",1,64,1,true,()->options.openRange,v->options.openRange=v),
                new Toggle("快捷潜影盒补充钥匙",()->options.quickShulker,v->options.quickShulker=v),
                new Toggle("随时自动丢弃试炼垃圾",()->options.autoDrop,v->options.autoDrop=v),
                new Trash("丢弃物品",()->options.trashItems,options::setTrashItems))),
            new Section("最优路径",List.of(
                new Numeric("水平半径","格",1,VaultOptions.MAX_PATH_RANGE_BLOCKS,1,true,
                    ()->options.pathRangeBlocks,value->options.pathRangeBlocks=value),
                new Actions("宝库路线",List.of(new Action("计算路径",calculatePath),new Action("清除路径",clearPath))))),
            new Section("按键",List.of(new Key("启动或停止","vault")))
        ));
    }

    private static List<String> kindLabels() {
        return java.util.Arrays.stream(VaultOptions.VaultKind.values()).map(kind->kind.label).toList();
    }

    private static List<String> excludedLabels() {
        return java.util.Arrays.stream(VaultOptions.ExcludedMode.values()).map(mode->mode.label).toList();
    }

    private static List<String> scopeLabels() {
        return java.util.Arrays.stream(VaultOptions.RefreshScope.values()).map(scope->scope.label).toList();
    }

    private static List<String> modeLabels() {
        return java.util.Arrays.stream(VaultOptions.RefreshMode.values()).map(mode->mode.label).toList();
    }

    private static Choice color(String label,Supplier<Integer> get,Consumer<Integer> set) {
        return new Choice(label,List.of(VaultColors.LABELS),
            ()->VaultColors.index(get.get()),index->set.accept(VaultColors.rgb(index)));
    }
}
