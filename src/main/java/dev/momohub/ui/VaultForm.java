package dev.momohub.ui;

import static dev.momohub.Texts.t;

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
            new Section(t("ui.display","显示"),List.of(
                new Choice(t("ui.vault_type","追踪宝库"),kindLabels(),()->options.kind.ordinal(),
                    index->options.kind=VaultOptions.VaultKind.values()[index]),
                color(t("ui.ominous_vault_color","不祥宝库颜色"),()->options.ominousColor,value->options.ominousColor=value),
                color(t("ui.regular_vault_color","普通宝库颜色"),()->options.normalColor,value->options.normalColor=value),
                new Numeric(t("ui.tracking_radius","追踪范围"),"格",VaultOptions.MIN_RANGE_BLOCKS,VaultOptions.MAX_RANGE_BLOCKS,1,true,
                    ()->VaultOptions.clampRange(options.rangeBlocks),
                    value->options.rangeBlocks=VaultOptions.clampRange(value)),
                new Toggle(t("ui.show_markers_and_route","显示追踪标记和路线"),()->options.renderTracking,value->options.renderTracking=value))),
            new Section(t("ui.tracking_line","追踪线"),List.of(
                new Toggle(t("ui.show_tracking_line","显示追踪线"),()->options.renderTracers,value->options.renderTracers=value),
                color(t("ui.line_color","追踪线颜色"),()->options.tracerColor,value->options.tracerColor=value),
                new Toggle(t("ui.show_only_with_specified_items","仅手持指定物品时显示"),()->options.tracerRequiresItem,
                    value->options.tracerRequiresItem=value),
                new TextList(t("ui.held_items","手持物品"),()->options.tracerItems,options::setTracerItems,
                    value->VaultOptions.validItemId(value)?null:t("ui.enter_a_valid_item_id","请输入有效的物品 ID")))),
            new Section(t("ui.enabled","已开启"),List.of(
                new Choice(t("ui.opened_vaults","已开启宝库"),excludedLabels(),()->options.excludedMode.ordinal(),
                    index->options.excludedMode=VaultOptions.ExcludedMode.values()[index]),
                color(t("ui.opened_vault_color","已开启颜色"),()->options.excludedColor,value->options.excludedColor=value),
                new Numeric(t("ui.reset_radius_current_account","重置附近宝库冷却 · 半径（仅本号）"),"格",1,VaultOptions.MAX_RESET_RADIUS,1,false,
                    ()->options.resetRadius,value->options.resetRadius=value,new Action(t("ui.reset_now","立即重置"),resetNearby)))),
            new Section(t("ui.refresh","刷新"),List.of(
                new Toggle(t("ui.enable_scheduled_reset","启用定时刷新"),()->options.refreshEnabled,value->options.refreshEnabled=value),
                new Choice(t("ui.reset_scope","刷新范围"),scopeLabels(),()->options.refreshScope.ordinal(),
                    index->options.refreshScope=VaultOptions.RefreshScope.values()[index]),
                new Choice(t("ui.reset_method","刷新方式"),modeLabels(),()->options.refreshMode.ordinal(),
                    index->options.refreshMode=VaultOptions.RefreshMode.values()[index]),
                new Numeric(t("ui.cooldown_max_100_days","冷却时间（最长 100 天）"),"秒",VaultOptions.MIN_REFRESH_SECONDS,VaultOptions.MAX_REFRESH_SECONDS,1,false,
                    ()->options.refreshCooldownSeconds,value->options.refreshCooldownSeconds=value),
                new Numeric(t("ui.daily_reset_hour","每日重置时刻"),"时",0,23,1,false,
                    ()->options.dailyResetHour,value->options.dailyResetHour=value))),
            new Section(t("ui.automation","自动化"),List.of(
                new Toggle(t("ui.auto_open_vaults","自动开宝库"),()->options.autoOpen,v->options.autoOpen=v),
                new Numeric(t("ui.action_range","操作范围"),"格",1,64,1,true,()->options.openRange,v->options.openRange=v),
                new Toggle(t("ui.refill_keys_from_shulker_boxes","快捷潜影盒补充钥匙"),()->options.quickShulker,v->options.quickShulker=v),
                new Toggle(t("ui.auto_drop_trial_loot","随时自动丢弃试炼垃圾"),()->options.autoDrop,v->options.autoDrop=v),
                new Trash(t("ui.items_to_drop","丢弃物品"),()->options.trashItems,options::setTrashItems))),
            new Section(t("ui.routing","最优路径"),List.of(
                new Numeric(t("ui.horizontal_radius","水平半径"),"格",1,VaultOptions.MAX_PATH_RANGE_BLOCKS,1,true,
                    ()->options.pathRangeBlocks,value->options.pathRangeBlocks=value),
                new Actions(t("ui.vault_route","宝库路线"),List.of(new Action(t("ui.calculate","计算路径"),calculatePath),new Action(t("ui.clear_route","清除路径"),clearPath))))),
            new Section(t("ui.keys","按键"),List.of(new Key(t("ui.toggle","启动或停止"),"vault")))
        ));
    }

    private static List<String> kindLabels() {
        return java.util.Arrays.stream(VaultOptions.VaultKind.values()).map(kind->t("vault.kind."+kind.name().toLowerCase(java.util.Locale.ROOT),kind.label)).toList();
    }

    private static List<String> excludedLabels() {
        return java.util.Arrays.stream(VaultOptions.ExcludedMode.values()).map(mode->t("vault.opened."+mode.name().toLowerCase(java.util.Locale.ROOT),mode.label)).toList();
    }

    private static List<String> scopeLabels() {
        return java.util.Arrays.stream(VaultOptions.RefreshScope.values()).map(scope->t("vault.scope."+scope.name().toLowerCase(java.util.Locale.ROOT),scope.label)).toList();
    }

    private static List<String> modeLabels() {
        return java.util.Arrays.stream(VaultOptions.RefreshMode.values()).map(mode->t("vault.refresh."+mode.name().toLowerCase(java.util.Locale.ROOT),mode.label)).toList();
    }

    private static Choice color(String label,Supplier<Integer> get,Consumer<Integer> set) {
        return new Choice(label,List.of(t("color.red","红"),t("color.orange","橙"),t("color.yellow","黄"),
            t("color.green","绿"),t("color.cyan","青"),t("color.blue","蓝"),t("color.purple","紫"),
            t("color.pink","粉"),t("color.white","白")),
            ()->VaultColors.index(get.get()),index->set.accept(VaultColors.rgb(index)));
    }
}
