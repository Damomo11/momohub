package dev.momohub.ui;

import dev.momohub.Preferences;
import dev.momohub.ui.ConfigForm.*;
import java.util.List;
import static dev.momohub.Texts.t;

/** Form definitions shared by the live page and the defaults used by row reset. */
final class HubForms {
    private HubForms() {}

    static ConfigForm form(String id, Preferences p) {
        return switch(id) {
            case "carpet" -> CarpetForm.create(p.carpetOptions());
            case "ghast" -> GhastForm.create(p.ghastOptions());
            case "players" -> PlayerForm.create(p.players);
            case "trident","beacon" -> new ConfigForm(List.of(
                new Section(t("ui.controls","使用与按键"),List.of(new Key(t("ui.toggle","启动或停止"),id)))));
            case "trade" -> TradeForm.create(p.tradeOptions());
            case "vault" -> VaultForm.create(p.vaultOptions(),p.calculateVaultPath,p.clearVaultPath,p.resetNearbyVaults);
            case "soul" -> SoulForm.create(p.soulOptions());
            case "crossbow" -> CrossbowForm.create(p.crossbowOptions());
            case "reply" -> ReplyForm.create(p);
            case "store" -> new ConfigForm(List.of(
                new Section(t("ui.storage","仓库"),List.of(
                    new Toggle(t("ui.servux_sync","Servux 同步"),()->p.store.servux,v->p.store.servux=v),
                    new Toggle(t("ui.quick_shulker_access","快捷潜影盒"),()->p.store.quickShulker,v->p.store.quickShulker=v),
                    new Toggle(t("ui.cushion_travel","坐垫 / 地毯移动"),()->p.store.cushion,v->p.store.cushion=v),
                    new Numeric(t("ui.sync_radius","同步半径"),"格",1,128,1,true,()->p.store.radius,v->p.store.radius=v,
                        new Action(t("ui.sync","开始同步"),p.syncStore)),
                    new Choice(t("store.aisle_axis","通道朝向"),List.of(t("store.axis_auto","自动"),
                        t("store.axis_x","X 轴（东西）"),t("store.axis_z","Z 轴（南北）")),()->p.store.aisleAxis,v->p.store.aisleAxis=v))),
                new Section(t("ui.reach","交互距离"),()->List.of(
                    new Toggle(t("store.auto_reach","自动读取 · %s",p.storeReach.get()),()->p.store.autoReach,v->p.store.autoReach=v),
                    new Numeric(t("ui.manual_reach","手动距离"),"格",1,64,1,true,()->p.store.reach,v->{p.store.reach=v;p.store.autoReach=false;}),
                    new Actions(t("ui.right_click_a_synced_barrel_to_open_storage","右键已扫描的木桶，自动打开库存页面"),List.of()))),
                new Section(t("ui.build_an_aisle","建造"),()->List.of(
                    new Numeric(t("ui.placement_reach_limit","试放上限"),"格",2,64,1,true,()->p.store.probeLimit,v->p.store.probeLimit=v),
                    new Actions(t("store.aisle_preview","通道宽 1 格、高 2 格 · %s",p.storePlan.get()),List.of(new Action(t("ui.build","开始建造"),p.buildStore))),
                    new Actions(t("ui.face_down_the_aisle_from_its_entrance_move_or_open_a_menu_to_sto","站在入口面朝通道，移动或打开菜单可停止"),List.of()))),
                new Section(t("ui.keys","按键"),List.of(new Key(t("ui.toggle","启动或停止"),"store")))));
            default -> throw new IllegalArgumentException(id);
        };
    }

    static List<Row> general(Preferences p) {
        return List.of(new Key(t("ui.open_menu","打开菜单"),"hub"),
            new Toggle(t("ui.shortcut_feedback","按键提示"),()->p.feedback,v->p.feedback=v),
            new Numeric(t("ui.ui_scale","界面缩放"),"%",75,100,1,true,()->p.scale,v->p.scale=v),
            new Choice(t("ui.card_size","功能尺寸"),List.of(t("ui.compact","紧凑"),t("ui.standard","标准"),t("ui.spacious","宽松")),()->p.size,v->p.size=v),
            new Actions(t("ui.feature_order","模块排序"),List.of(new Action(t("ui.restore","恢复默认"),p::resetOrder))));
    }
}
