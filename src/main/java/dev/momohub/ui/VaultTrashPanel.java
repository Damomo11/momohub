package dev.momohub.ui;

import static dev.momohub.Texts.t;

import dev.momohub.vault.VaultTrash;
import dev.momohub.vault.VaultTrash.Node;
import dev.momohub.store.StoreSearch;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.LinkedHashSet;
import java.util.Set;
import static dev.momohub.ui.Glyph.*;
import static dev.momohub.ui.Pen.*;

final class VaultTrashPanel {
    private static final int INK=0x193456,SUB=0x405879,BLUE=0x2167BC,ON=0x1776C5;
    private static final int TOP=181,GAP=40,LIMIT=10;
    private record Entry(Node node,int depth) {}
    private final Set<Node> expanded=new HashSet<>();
    private final List<Entry> rows=new ArrayList<>();
    private List<String> matches;
    final List<Hub.ItemIcon> icons=new ArrayList<>();
    private int offset;

    void reset() {
        expanded.clear();
        filter("");
    }

    void filter(String text) {
        offset=0;
        String query=text.strip().toLowerCase(Locale.ROOT);
        if(query.isEmpty()) {
            matches=null;
            rebuild();
            return;
        }
        rows.clear();
        search(VaultTrash.ROOT,query);
        matches=rows.stream().map(e->e.node.ids().getFirst()).toList();
    }

    private void search(Node parent,String query) {
        for(var child:parent.children()) {
            boolean found=query.isEmpty() || StoreSearch.index(child.label()+" "+child.displayName()).contains(query);
            if(child.group()) search(child,found?"":query);
            else if(found || child.icon().contains(query) || child.ids().getFirst().contains(query)
                || alias(child.icon()).contains(query)) rows.add(new Entry(child,0));
        }
    }

    private static String alias(String icon) {
        return switch(icon) {
            case "minecraft:emerald_block" -> StoreSearch.index("绿块");
            case "minecraft:golden_carrot" -> StoreSearch.index("金萝卜")+" jinluobo jinhuluobo";
            case "minecraft:flow_banner_pattern" -> StoreSearch.index("涡流图案");
            default -> "";
        };
    }

    private void rebuild() {
        rows.clear();
        append(VaultTrash.ROOT,0);
        scroll(0);
    }
    private void append(Node parent,int depth) {
        for(var child:parent.children()) {
            rows.add(new Entry(child,depth));
            if(expanded.contains(child)) append(child,depth+1);
        }
    }
    private void expand(Node node,int index) {
        boolean open=expanded.add(node);
        if(!open) expanded.remove(node);
        rebuild();
        if(open && index-offset>=LIMIT-2) scroll(index-offset);
    }
    void scroll(int step) {
        offset=Math.clamp(offset+step,0,Math.max(0,rows.size()-LIMIT));
    }
    int height() { return 165+Math.clamp(rows.size(),1,LIMIT)*GAP; }

    void paint(Hub hub,Pen p,ConfigForm.Trash trash,Runnable save,Runnable close) {
        icons.clear();
        var selected=new HashSet<>(trash.get().get());
        p.title(trash.label(),258,114,25,INK);
        p.label(t("common.selected_of","已选 %s/%s",selected.size(),VaultTrash.ROOT.ids().size()),380,115,17,BLUE);
        var scope=matches==null?VaultTrash.ROOT.ids():matches;
        if(!scope.isEmpty()) {
            hub.configButton(p,"trashAll",537,96,102,matches==null?t("ui.select_all","全选"):t("ui.select_results","全选结果"),()->{
                var next=new LinkedHashSet<>(trash.get().get());
                next.addAll(scope);
                trash.set().accept(matches==null?scope:List.copyOf(next));
                save.run();
            });
            hub.configButton(p,"trashClear",647,96,102,matches==null?t("ui.clear","清空"):t("ui.clear_results","取消结果"),()->{
                var next=new LinkedHashSet<>(trash.get().get());
                next.removeAll(scope);
                trash.set().accept(List.copyOf(next));
                save.run();
            });
        } else p.center(t("ui.no_matching_items","没有匹配的物品"),528,TOP+18,17,SUB);
        boolean hot=hub.target("editClose",765,91,46,46,close);
        X.at(p,788,114,22,hot?ON:INK);
        for(int i=offset;i<Math.min(rows.size(),offset+LIMIT);i++) {
            var entry=rows.get(i);
            var node=entry.node;
            int x=257+entry.depth*22,y=TOP+(i-offset)*GAP,index=i;
            int count=node.count(selected);
            boolean full=count==node.ids().size(),partial=!full && count>0;
            Runnable toggle=()->{trash.set().accept(node.toggle(trash.get().get()));save.run();};
            boolean hover=hub.target("trashRow"+i,x,y,798-x,36,node.group()?()->expand(node,index):toggle);
            boolean overBox=node.group() && hub.target("trashCheck"+i,718,y,47,36,toggle);
            p.fill(round(x,y,798-x,36,10),alpha(ON,hover||overBox?36:full?29:node.group()?17:7));
            icons.add(new Hub.ItemIcon(node.icon(),x+22,y+18));
            int labelWidth=(node.group()?625:718)-x-44;
            p.text(p.fit(node.displayName(),labelWidth,17,node.group()),x+44,y+18,17,full?BLUE:INK,node.group(),false);
            if(node.group()) {
                p.center(count+" / "+node.ids().size(),659,y+18,16,count>0?BLUE:SUB);
                (expanded.contains(node)?DOWN:NEXT).at(p,779,y+18,19,BLUE);
            }
            var box=round(731,y+8,20,20,5);
            p.fill(box,count>0?BLUE:0xFFFFFF);
            p.line(box,count>0||overBox?BLUE:0x93ACC9,1.5);
            if(full) CHECK.at(p,741,y+18,17,0xFFFFFF);
            if(partial) p.fill(round(735,y+17,12,2,1),0xFFFFFF);
        }
        int footer=83+height()-35;
        p.label(t("ui.drops_whole_stacks_keeps_offhand_items_and_diamond_gear_with_3_e","整组丢弃，保留副手及三种附魔以上的钻石装备。"),259,footer,15,0x934622);
        if(rows.size()>LIMIT) {
            int track=GAP*LIMIT-4,thumb=Math.max(22,track*LIMIT/rows.size());
            int y=TOP+(track-thumb)*offset/(rows.size()-LIMIT);
            p.fill(round(806,TOP,5,track,3),alpha(INK,20));
            p.fill(round(806,y,5,thumb,3),alpha(ON,151));
            if(offset>0) hub.configButton(p,"trashPrev",609,footer-18,89,t("ui.previous","上一页"),()->scroll(-LIMIT));
            if(offset+LIMIT<rows.size()) hub.configButton(p,"trashNext",708,footer-18,89,t("ui.next","下一页"),()->scroll(LIMIT));
        }
    }
}
