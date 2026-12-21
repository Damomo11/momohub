package dev.momohub;

import java.util.List;
import java.util.Locale;

/** Keep stable ids for saved preferences. Gameplay is deliberately outside this catalog. */
public record Feature(String id, String name, Group group, String keywords, int accent) {
    public enum Group {
        AUTOMATION("自动化"), ASSIST("辅助"), EXPLORE("探索");
        public final String label;
        Group(String label) { this.label = label; }
    }

    public static final Feature SHULKER = new Feature("shulker", "快捷潜影盒优化", Group.ASSIST,
        "潜影盒兼容 kuaijieqianyingheyouhua kjqyhyh qyh jianrong qyhjr axshulker box", 0xBC91FF);
    public static final List<Feature> ALL = List.of(
        SHULKER,
        new Feature("carpet", "自动地毯画", Group.AUTOMATION, "zidongditanhua zddth carpet map", 0xFFA26A),
        new Feature("ghast", "乐魂控制加强", Group.ASSIST, "lehunkongzhijiaqiang lhkzjq happy ghast", 0x8ECEFF),
        new Feature("trade", "自动交易", Group.AUTOMATION, "zidongjiaoyi zdjy trade villager", 0x54DCAD),
        new Feature("vault", "宝库追踪", Group.EXPLORE, "不祥宝库 普通宝库 baokuzhuizong bkbkzz bkzz ominous vault normal", 0x54DCE6),
        new Feature("crossbow", "自动弩", Group.AUTOMATION, "zidongnu zdn crossbow", 0xFFBF64),
        new Feature("reply", "自动回复", Group.AUTOMATION, "基于按钮命令的自动回复 anniu mingling zidonghuifu zdhf command reply", 0xFB8BAF),
        new Feature("soul", "灵魂出窍加强", Group.EXPLORE, "linghunchuqiaojiaqiang lhcqjq freecam camera", 0x9C9BFF),
        new Feature("store", "木桶仓库", Group.ASSIST, "全物品 存取 库存 mutongcangku mtck store barrel servux", 0xEDAB56)
    );

    public boolean toggleOnly() { return this==SHULKER; }
    public boolean hasForm() {
        return !toggleOnly();
    }
    public boolean preview() { return this!=SHULKER && !hasForm(); }

    public String fullName() {
        return name;
    }

    public boolean matches(String query) {
        String q = query.strip().toLowerCase(Locale.ROOT).replace(" ", "");
        return (name + group.label + id + keywords.replace(" ", "")).contains(q);
    }
}
