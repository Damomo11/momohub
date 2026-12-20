package dev.momohub.ui;

import dev.momohub.crossbow.CrossbowOptions;
import java.util.List;
import static dev.momohub.ui.ConfigForm.*;

final class CrossbowForm {
    static ConfigForm create(CrossbowOptions o) {
        return new ConfigForm(List.of(
            new Section("补货",List.of(
                new Toggle("潜影盒补货 · AxShulkers",()->o.refill,v->o.refill=v),
                new Numeric("每次最多取出","个",1,64,1,true,()->o.amount,v->o.amount=v))),
            new Section("按键",List.of(new Key("启动或停止","crossbow")))
        ));
    }
}
