package dev.momohub.vault;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import dev.momohub.Texts;

/** Individual item ids and explicit potion-arrow selections. */
public final class VaultTrash {
    public static final String POISON_ARROWS="minecraft:tipped_arrow";
    public static final String OTHER_TIPPED_ARROWS="momohub:other_tipped_arrows";

    private VaultTrash() {}

    public record Node(String label,String icon,String translationKey,List<Node> children,List<String> ids) {
        public boolean group() { return !children.isEmpty(); }
        public String displayName() {
            if(translationKey!=null) return Texts.t("vault.drop."+translationKey,label);
            String path=icon.replace(':','.');
            return Texts.game("item."+path,Texts.game("block."+path,label));
        }
        public int count(Collection<String> selected) {
            return (int)ids.stream().filter(selected::contains).count();
        }
        public List<String> toggle(Collection<String> selected) {
            var result=new LinkedHashSet<>(selected);
            if(result.containsAll(ids)) result.removeAll(ids);
            else result.addAll(ids);
            return List.copyOf(result);
        }
    }

    private static Node item(String id,String label) {
        return new Node(label,"minecraft:"+id,null,List.of(),List.of("minecraft:"+id));
    }
    private static Node namedItem(String id,String label) {
        return new Node(label,"minecraft:"+id,id,List.of(),List.of("minecraft:"+id));
    }
    private static Node group(String key,String label,String icon,Node... nodes) {
        var children=List.of(nodes);
        return new Node(label,"minecraft:"+icon,key,children,children.stream().flatMap(n->n.ids.stream()).toList());
    }

    public static final Node ROOT=group("all","全部","vault",
        group("vault_loot","宝库类","vault",
            item("wind_charge","风弹"),item("emerald","绿宝石"),item("iron_ingot","铁锭"),
            item("iron_block","铁块"),item("emerald_block","绿宝石块"),
            namedItem("golden_carrot","金胡萝卜（保留副手）"),
            item("honey_bottle","蜂蜜瓶"),item("ominous_bottle","不祥之瓶"),
            group("tipped_arrows","药水箭","tipped_arrow",
                namedItem("tipped_arrow","剧毒之箭"),
                new Node("其他药水箭（含增益）","minecraft:tipped_arrow","other_tipped_arrows",List.of(),List.of(OTHER_TIPPED_ARROWS))),
            namedItem("enchanted_book","附魔书（保留风爆）"),
            item("golden_apple","金苹果"),item("enchanted_golden_apple","附魔金苹果"),
            group("armor_trims","盔甲纹饰","bolt_armor_trim_smithing_template",
                namedItem("bolt_armor_trim_smithing_template","镶铆盔甲纹饰"),
                namedItem("flow_armor_trim_smithing_template","涡流盔甲纹饰")),
            group("music_discs","音乐唱片","music_disc_precipice",
                namedItem("music_disc_precipice","Precipice"),namedItem("music_disc_creator","Creator"),
                namedItem("music_disc_creator_music_box","Creator（音乐盒）")),
            item("guster_banner_pattern","旋风旗帜图案"),item("flow_banner_pattern","涡流旗帜图案")),
        group("other_loot","战利品类","bow",
            item("rotten_flesh","腐肉"),item("spider_eye","蜘蛛眼"),item("bone","骨头"),
            item("arrow","箭矢"),item("gunpowder","火药"),item("bow","弓"),item("crossbow","弩"),
            item("shield","盾牌"),item("iron_chestplate","铁胸甲"),item("iron_axe","铁斧"),
            namedItem("diamond_chestplate","钻石胸甲（保留三种及以上附魔）"),
            namedItem("diamond_axe","钻石斧（保留三种及以上附魔）")),
        group("blocks","方块类","tuff_bricks",
            group("tuff","凝灰岩系","tuff",
                item("tuff","凝灰岩"),item("tuff_slab","凝灰岩台阶"),item("tuff_stairs","凝灰岩楼梯"),item("tuff_wall","凝灰岩墙"),
                item("polished_tuff","磨制凝灰岩"),item("polished_tuff_slab","磨制凝灰岩台阶"),
                item("polished_tuff_stairs","磨制凝灰岩楼梯"),item("polished_tuff_wall","磨制凝灰岩墙"),
                item("tuff_bricks","凝灰岩砖"),item("tuff_brick_slab","凝灰岩砖台阶"),
                item("tuff_brick_stairs","凝灰岩砖楼梯"),item("tuff_brick_wall","凝灰岩砖墙"),
                item("chiseled_tuff","雕纹凝灰岩"),item("chiseled_tuff_bricks","雕纹凝灰岩砖")),
            group("copper","铜系","copper_block",
                copper("copper_block","铜块"),copper("cut_copper","切制铜块"),
                copper("cut_copper_slab","切制铜台阶"),copper("cut_copper_stairs","切制铜楼梯"),
                copper("chiseled_copper","雕纹铜块"),copper("copper_grate","铜格栅"),
                copper("copper_bulb","铜灯"),copper("copper_door","铜门"),copper("copper_trapdoor","铜活板门"))));

    private static Node copper(String base,String label) {
        String[] stages={"","exposed_","weathered_","oxidized_"};
        String[] names={"","斑驳的","锈蚀的","氧化的"};
        var variants=new ArrayList<Node>();
        for(boolean wax:new boolean[]{false,true}) for(int i=0;i<stages.length;i++) {
            String id=base.equals("copper_block") && i>0?"copper":base;
            variants.add(item((wax?"waxed_":"")+stages[i]+id,(wax?"涂蜡的"+names[i].replace("的",""):names[i])+label));
        }
        return group(null,label,base,variants.toArray(Node[]::new));
    }
}
