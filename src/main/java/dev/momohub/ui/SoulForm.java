package dev.momohub.ui;

import static dev.momohub.Texts.t;

import dev.momohub.soul.SoulOptions;
import java.util.List;
import static dev.momohub.ui.ConfigForm.*;

final class SoulForm {
    static ConfigForm create(SoulOptions o) {
        return new ConfigForm(List.of(
            new Section(t("ui.camera","镜头"),List.of(
                new Numeric(t("ui.movement_speed","移动速度"),"",5,1000,100,true,()->o.speed,v->o.speed=v),
                new Toggle(t("ui.momentum","移动惯性"),()->o.cameraInertia,v->o.cameraInertia=v),
                new Toggle(t("ui.remember_camera_position","记住镜头位置"),()->o.rememberCameraPos,v->o.rememberCameraPos=v))),
            new Section(t("ui.interaction","交互"),List.of(
                new Choice(t("ui.crosshair_origin","准星来源"),List.of(t("ui.camera_2","灵魂"),t("ui.player","本体"),t("ui.off","关闭")),()->o.crosshair,v->o.crosshair=v),
                new Toggle(t("ui.interact_with_entities","与实体交互"),()->o.entityInteract,v->o.entityInteract=v),
                new Toggle(t("ui.detect_placement_protocol","自动适配放置协议"),()->o.placement,v->o.placement=v),
                new Toggle(t("ui.sync_sneaking","同步潜行"),()->o.shiftPassthrough,v->o.shiftPassthrough=v))),
            new Section(t("ui.distance","距离"),()->List.of(
                new Toggle(t("store.auto_reach","自动读取 · %s",o.reachLabel.get()),()->o.autoReach,v->{o.autoReach=v;if(v)o.autoRaiseReach=false;}),
                new Numeric(t("ui.manual_placement_reach","手动放置距离"),"格",1,128,2,true,()->o.place,v->{o.place=v;o.autoReach=false;}),
                new Numeric(t("ui.manual_breaking_reach","手动破坏距离"),"格",1,128,2,true,()->o.destroy,v->{o.destroy=v;o.autoReach=false;}),
                new Numeric(t("ui.manual_entity_reach","手动实体交互距离"),"格",1,128,2,true,()->o.entity,v->{o.entity=v;o.autoReach=false;}),
                new Toggle(t("ui.increase_reach_in_singleplayer","单人世界永久提高交互距离"),()->o.autoRaiseReach,v->{o.autoRaiseReach=v;if(v)o.autoReach=false;}))),
            new Section(t("ui.display","显示"),List.of(
                new Toggle(t("ui.show_player","显示本体"),()->o.showBody,v->o.showBody=v),
                new Toggle(t("ui.show_hands","显示手部"),()->o.showHand,v->o.showHand=v),
                new Toggle(t("ui.show_hotbar","显示快捷栏"),()->o.showHotbar,v->o.showHotbar=v),
                new Toggle(t("ui.show_hud","显示状态栏"),()->o.showStatusBars,v->o.showStatusBars=v),
                new Toggle(t("ui.clear_view","清晰视野"),()->o.clearVision,v->o.clearVision=v))),
            new Section(t("ui.return","回魂"),List.of(
                new Toggle(t("ui.return_on_damage","受伤时自动回魂"),()->o.autoReturnOnDamage,v->o.autoReturnOnDamage=v),
                new Numeric(t("ui.return_health_threshold","回魂生命阈值"),"点",1,80,2,true,()->o.health,v->o.health=v))),
            new Section(t("ui.keys","按键"),List.of(
                new Key(t("ui.toggle_free_camera","出窍或回魂"),"soul"),
                new Key(t("ui.reset_camera","镜头归位"),"soul.home"),
                new Key(t("ui.walk_toward_crosshair","本体走向准星"),"soul.walk"),
                new Key(t("ui.hold_to_snap_view","按住吸附视角"),"soul.snap")))
        ));
    }
}
