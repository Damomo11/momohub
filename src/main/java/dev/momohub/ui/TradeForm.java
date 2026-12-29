package dev.momohub.ui;

import static dev.momohub.Texts.t;

import dev.momohub.trade.TradeOptions;
import dev.momohub.trade.VillagerProfessionCatalog;
import java.util.List;
import static dev.momohub.ui.ConfigForm.*;

final class TradeForm {
    private TradeForm() {}

    static ConfigForm create(TradeOptions options) {
        return new ConfigForm(List.of(
            new Section(t("ui.targets","目标"),List.of(
                new MultiChoice(t("ui.villager_professions_empty_for_all","交易村民职业（留空为全部）"),VillagerProfessionCatalog.labels(),
                    ()->VillagerProfessionCatalog.builtinSelection(options.villagerProfession),
                    values->options.villagerProfession=VillagerProfessionCatalog.builtinValue(values)),
                new Numeric(t("ui.villager_search_radius","交易检测范围"),"格",0,(int)(TradeOptions.MAX_RANGE*2),2,true,
                    ()->(int)Math.round(options.tradeRange*2),value->options.tradeRange=value/2.0),
                new Numeric(t("ui.round_cooldown","每轮冷却"),"秒",0,TradeOptions.MAX_TRADE_COOLDOWN_TICKS,20,true,
                    ()->options.tradeCooldownTicks,value->options.tradeCooldownTicks=value),
                new Numeric(t("ui.target_cooldown","目标冷却"),"秒",0,TradeOptions.MAX_TARGET_COOLDOWN_TICKS,20,true,
                    ()->options.villagerCooldownTicks,value->options.villagerCooldownTicks=value),
                new Toggle(t("ui.pause_while_sneaking","潜行时暂停"),()->options.sneak,value->options.sneak=value))),
            new Section(t("ui.drop_items","丢弃"),List.of(
                new Choice(t("ui.drop_mode","丢弃模式"),List.of(t("ui.disabled","禁用"),t("ui.drop_after_trading_keep_one_per_slot","交易后丢弃，每格留一个")),
                    ()->options.dropMode.ordinal(),index->options.dropMode=TradeOptions.DropMode.values()[index]),
                new TextList(t("ui.items_to_drop","丢弃物品"),()->TradeOptions.list(options.dropItems),
                    values->options.dropItems=TradeOptions.csv(values)))),
            new Section(t("ui.advanced","进阶"),List.of(
                new TextList(t("ui.custom_profession_ids","自定义职业 ID"),()->TradeOptions.list(options.customProfessions),
                    values->options.customProfessions=TradeOptions.csv(values)),
                new Toggle(t("ui.fishing_mode","捕鱼模式"),()->options.fishingMode,value->options.fishingMode=value),
                new Toggle(t("ui.close_trade_screen","交易后关闭界面"),()->options.autoCloseMerchantScreen,value->options.autoCloseMerchantScreen=value),
                new Toggle(t("ui.resume_last_round","继续上次进度"),()->options.resumeTradeProgress,value->options.resumeTradeProgress=value),
                new Toggle(t("ui.debug_messages","调试信息"),()->options.debug,value->options.debug=value))),
            new Section(t("ui.keys","按键"),List.of(new Key(t("ui.toggle","启动或停止"),"trade")))
        ));
    }
}
