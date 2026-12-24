package dev.momohub.ui;

import dev.momohub.soul.SoulOptions;
import java.util.List;
import static dev.momohub.ui.ConfigForm.*;

final class SoulForm {
    static ConfigForm create(SoulOptions o) {
        return new ConfigForm(List.of(
            new Section("镜头",List.of(
                new Numeric("移动速度","",5,1000,100,true,()->o.speed,v->o.speed=v),
                new Toggle("移动惯性",()->o.cameraInertia,v->o.cameraInertia=v),
                new Toggle("记住镜头位置",()->o.rememberCameraPos,v->o.rememberCameraPos=v))),
            new Section("交互",List.of(
                new Choice("准星来源",List.of("灵魂","本体","关闭"),()->o.crosshair,v->o.crosshair=v),
                new Toggle("与实体交互",()->o.entityInteract,v->o.entityInteract=v),
                new Toggle("自动适配放置协议",()->o.placement,v->o.placement=v),
                new Toggle("同步潜行",()->o.shiftPassthrough,v->o.shiftPassthrough=v))),
            new Section("距离",()->List.of(
                new Toggle("自动读取 · "+o.reachLabel.get(),()->o.autoReach,v->{o.autoReach=v;if(v)o.autoRaiseReach=false;}),
                new Numeric("手动放置距离","格",1,128,2,true,()->o.place,v->{o.place=v;o.autoReach=false;}),
                new Numeric("手动破坏距离","格",1,128,2,true,()->o.destroy,v->{o.destroy=v;o.autoReach=false;}),
                new Numeric("手动实体交互距离","格",1,128,2,true,()->o.entity,v->{o.entity=v;o.autoReach=false;}),
                new Toggle("单人世界永久提高交互距离",()->o.autoRaiseReach,v->{o.autoRaiseReach=v;if(v)o.autoReach=false;}))),
            new Section("显示",List.of(
                new Toggle("显示本体",()->o.showBody,v->o.showBody=v),
                new Toggle("显示手部",()->o.showHand,v->o.showHand=v),
                new Toggle("显示快捷栏",()->o.showHotbar,v->o.showHotbar=v),
                new Toggle("显示状态栏",()->o.showStatusBars,v->o.showStatusBars=v),
                new Toggle("清晰视野",()->o.clearVision,v->o.clearVision=v))),
            new Section("回魂",List.of(
                new Toggle("受伤时自动回魂",()->o.autoReturnOnDamage,v->o.autoReturnOnDamage=v),
                new Numeric("回魂生命阈值","点",1,80,2,true,()->o.health,v->o.health=v))),
            new Section("按键",List.of(
                new Key("出窍或回魂","soul"),
                new Key("镜头归位","soul.home"),
                new Key("本体走向准星","soul.walk"),
                new Key("按住吸附视角","soul.snap")))
        ));
    }
}
