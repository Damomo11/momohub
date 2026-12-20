package dev.momohub.ui;

import dev.momohub.trade.TradeOptions;
import dev.momohub.trade.VillagerProfessionCatalog;
import java.util.List;
import static dev.momohub.ui.ConfigForm.*;

final class TradeForm {
    private TradeForm() {}

    static ConfigForm create(TradeOptions options) {
        return new ConfigForm(List.of(
            new Section("目标",List.of(
                new MultiChoice("交易村民职业（留空为全部）",VillagerProfessionCatalog.labels(),
                    ()->VillagerProfessionCatalog.builtinSelection(options.villagerProfession),
                    values->options.villagerProfession=VillagerProfessionCatalog.builtinValue(values)),
                new Numeric("交易检测范围","格",0,(int)(TradeOptions.MAX_RANGE*2),2,true,
                    ()->(int)Math.round(options.tradeRange*2),value->options.tradeRange=value/2.0),
                new Numeric("每轮冷却","秒",0,TradeOptions.MAX_TRADE_COOLDOWN_TICKS,20,true,
                    ()->options.tradeCooldownTicks,value->options.tradeCooldownTicks=value),
                new Numeric("目标冷却","秒",0,TradeOptions.MAX_TARGET_COOLDOWN_TICKS,20,true,
                    ()->options.villagerCooldownTicks,value->options.villagerCooldownTicks=value),
                new Toggle("潜行时暂停",()->options.sneak,value->options.sneak=value))),
            new Section("丢弃",List.of(
                new Choice("丢弃模式",List.of("禁用","交易后丢弃，每格留一个"),
                    ()->options.dropMode.ordinal(),index->options.dropMode=TradeOptions.DropMode.values()[index]),
                new TextList("丢弃物品",()->TradeOptions.list(options.dropItems),
                    values->options.dropItems=TradeOptions.csv(values)))),
            new Section("进阶",List.of(
                new TextList("自定义职业 ID",()->TradeOptions.list(options.customProfessions),
                    values->options.customProfessions=TradeOptions.csv(values)),
                new Toggle("捕鱼模式",()->options.fishingMode,value->options.fishingMode=value),
                new Toggle("交易后关闭界面",()->options.autoCloseMerchantScreen,value->options.autoCloseMerchantScreen=value),
                new Toggle("继续上次进度",()->options.resumeTradeProgress,value->options.resumeTradeProgress=value),
                new Toggle("调试信息",()->options.debug,value->options.debug=value))),
            new Section("按键",List.of(new Key("启动或停止","trade")))
        ));
    }
}
