package dev.momohub.ui;

import static dev.momohub.Texts.t;

import dev.momohub.crossbow.CrossbowOptions;
import java.util.List;
import static dev.momohub.ui.ConfigForm.*;

final class CrossbowForm {
    static ConfigForm create(CrossbowOptions o) {
        return new ConfigForm(List.of(
            new Section(t("ui.refill","补货"),List.of(
                new Toggle(t("ui.axshulkers_refill","潜影盒补货 · AxShulkers"),()->o.refill,v->o.refill=v),
                new Numeric(t("ui.max_per_refill","每次最多取出"),"个",1,64,1,true,()->o.amount,v->o.amount=v))),
            new Section(t("ui.keys","按键"),List.of(new Key(t("ui.toggle","启动或停止"),"crossbow")))
        ));
    }
}
