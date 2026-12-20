package dev.momohub.ui;

import dev.momohub.carpet.CarpetOptions;
import java.util.List;
import static dev.momohub.carpet.CarpetOptions.Value.*;
import static dev.momohub.ui.ConfigForm.*;

final class CarpetForm {
    private CarpetForm() {}

    static ConfigForm create(CarpetOptions options) {
        return new ConfigForm(List.of(
            new Section("打印",List.of(
                number(options,COLUMNS,"每批打印列数","列",1,true),
                number(options,REACH,"放置搜索距离","格",1,false),
                number(options,BATCH,"单批放置上限","块",1,true),
                new Choice("放置顺序",List.of("由近到远","按扫描顺序"),()->options.nearest?0:1,
                    index->options.nearest=index==0),
                number(options,SUPPLY,"额外补货量","块",1,true))),
            new Section("制图",List.of(
                new Toggle("用投影名命名地图",()->options.nameMaps,value->options.nameMaps=value),
                number(options,BETWEEN_MAPS,"两张地图间隔","秒",20,true))),
            new Section("进阶",List.of(
                number(options,ACTION,"操作间隔","秒",20,true),
                number(options,RETRY,"放置失败重试间隔","秒",20,true),
                number(options,RESTART,"任务重启等待","秒",1,false),
                new Toggle("视角跟随行走",()->options.followWalking,value->options.followWalking=value)
            )),
            new Section("按键",List.of(new Key("启动或停止","carpet")))
        ));
    }

    private static Numeric number(CarpetOptions options,CarpetOptions.Value value,String label,
                                  String unit,int perUnit,boolean slider) {
        return new Numeric(label,unit,value.min,value.max,perUnit,slider,
            ()->options.get(value),amount->options.set(value,amount));
    }
}
