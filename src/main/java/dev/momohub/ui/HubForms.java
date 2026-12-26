package dev.momohub.ui;

import dev.momohub.Preferences;
import dev.momohub.ui.ConfigForm.*;
import java.util.List;

/** Form definitions shared by the live page and the defaults used by row reset. */
final class HubForms {
    private HubForms() {}

    static ConfigForm form(String id, Preferences p) {
        return switch(id) {
            case "carpet" -> CarpetForm.create(p.carpetOptions());
            case "ghast" -> GhastForm.create(p.ghastOptions());
            case "players" -> PlayerForm.create(p.players);
            case "trident","beacon" -> new ConfigForm(List.of(
                new Section("使用与按键",List.of(new Key("启动或停止",id)))));
            case "trade" -> TradeForm.create(p.tradeOptions());
            case "vault" -> VaultForm.create(p.vaultOptions(),p.calculateVaultPath,p.clearVaultPath,p.resetNearbyVaults);
            case "soul" -> SoulForm.create(p.soulOptions());
            case "crossbow" -> CrossbowForm.create(p.crossbowOptions());
            case "reply" -> ReplyForm.create(p);
            case "store" -> new ConfigForm(List.of(
                new Section("仓库",List.of(
                    new Toggle("Servux 同步",()->p.store.servux,v->p.store.servux=v),
                    new Toggle("快捷潜影盒",()->p.store.quickShulker,v->p.store.quickShulker=v),
                    new Toggle("坐垫 / 地毯移动",()->p.store.cushion,v->p.store.cushion=v),
                    new Numeric("同步半径","格",1,128,1,true,()->p.store.radius,v->p.store.radius=v,
                        new Action("开始同步",p.syncStore)),
                    new Actions("右键已扫描的木桶，自动打开库存页面",List.of()))),
                new Section("交互距离",()->List.of(
                    new Toggle("自动读取 · "+p.storeReach.get(),()->p.store.autoReach,v->p.store.autoReach=v),
                    new Numeric("手动距离","格",1,64,1,true,()->p.store.reach,v->{p.store.reach=v;p.store.autoReach=false;}))),
                new Section("示例建造",()->List.of(
                    new Numeric("试放上限","格",2,64,1,true,()->p.store.probeLimit,v->p.store.probeLimit=v),
                    new Actions("竖直圆环 · "+p.storePlan.get(),List.of(new Action("开始建造",p.buildStore))),
                    new Actions("站在圆心，面朝通道方向，移动或打开菜单停止",List.of()))),
                new Section("按键",List.of(new Key("启动或停止","store")))));
            default -> throw new IllegalArgumentException(id);
        };
    }

    static List<Row> general(Preferences p) {
        return List.of(new Key("打开菜单","hub"),
            new Toggle("按键提示",()->p.feedback,v->p.feedback=v),
            new Numeric("界面缩放","%",75,100,1,true,()->p.scale,v->p.scale=v),
            new Choice("功能尺寸",List.of("紧凑","标准","宽松"),()->p.size,v->p.size=v),
            new Actions("模块排序",List.of(new Action("恢复默认",p::resetOrder))));
    }
}
