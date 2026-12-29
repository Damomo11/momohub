package dev.momohub.ui;

import static dev.momohub.Texts.t;

import dev.momohub.carpet.CarpetOptions;
import java.util.List;
import static dev.momohub.carpet.CarpetOptions.Value.*;
import static dev.momohub.ui.ConfigForm.*;

final class CarpetForm {
    private CarpetForm() {}

    static ConfigForm create(CarpetOptions options) {
        return new ConfigForm(List.of(
            new Section(t("ui.printing","打印"),List.of(
                number(options,COLUMNS,t("ui.columns_per_batch","每批打印列数"),"列",1,true),
                number(options,REACH,t("ui.placement_search_range","放置搜索距离"),"格",1,false),
                number(options,BATCH,t("ui.max_blocks_per_batch","单批放置上限"),"块",1,true),
                new Choice(t("ui.placement_order","放置顺序"),List.of(t("ui.nearest_first","由近到远"),t("ui.scan_order","按扫描顺序")),()->options.nearest?0:1,
                    index->options.nearest=index==0),
                number(options,SUPPLY,t("ui.extra_supplies","额外补货量"),"块",1,true))),
            new Section(t("ui.maps","制图"),List.of(
                new Toggle(t("ui.use_schematic_name","用投影名命名地图"),()->options.nameMaps,value->options.nameMaps=value),
                number(options,BETWEEN_MAPS,t("ui.delay_between_maps","两张地图间隔"),"秒",20,true))),
            new Section(t("ui.advanced","进阶"),List.of(
                number(options,ACTION,t("ui.action_delay","操作间隔"),"秒",20,true),
                number(options,RETRY,t("ui.placement_retry_delay","放置失败重试间隔"),"秒",20,true),
                number(options,RESTART,t("ui.restart_delay","任务重启等待"),"秒",1,false),
                new Toggle(t("ui.face_movement_direction","视角跟随行走"),()->options.followWalking,value->options.followWalking=value)
            )),
            new Section(t("ui.keys","按键"),List.of(new Key(t("ui.toggle","启动或停止"),"carpet")))
        ));
    }

    private static Numeric number(CarpetOptions options,CarpetOptions.Value value,String label,
                                  String unit,int perUnit,boolean slider) {
        return new Numeric(label,unit,value.min,value.max,perUnit,slider,
            ()->options.get(value),amount->options.set(value,amount));
    }
}
