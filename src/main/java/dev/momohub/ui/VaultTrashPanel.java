package dev.momohub.ui;

import dev.momohub.vault.VaultTrash;
import dev.momohub.vault.VaultTrash.Node;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import static dev.momohub.ui.Glyph.*;
import static dev.momohub.ui.Pen.*;

final class VaultTrashPanel {
    private static final int INK=0x193456,SUB=0x405879,BLUE=0x2167BC,ON=0x1776C5;
    private static final int TOP=181,GAP=40,LIMIT=10;
    private record Entry(Node node,int depth) {}
    private final Set<Node> expanded=new HashSet<>();
    private final List<Entry> rows=new ArrayList<>();
    final List<Hub.ItemIcon> icons=new ArrayList<>();
    private int offset;

    void reset() {
        expanded.clear();
        rebuild();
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
    int height() { return 165+Math.min(rows.size(),LIMIT)*GAP; }

    void paint(Hub hub,Pen p,ConfigForm.Trash trash,Runnable save,Runnable close) {
        icons.clear();
        var selected=new HashSet<>(trash.get().get());
        p.title(trash.label(),258,121,25,INK);
        p.label("已选 "+selected.size()+" / "+VaultTrash.ROOT.ids().size(),380,122,17,BLUE);
        hub.configButton(p,"trashAll",549,103,88,"全选",()->{
            trash.set().accept(VaultTrash.ROOT.ids());
            save.run();
        });
        hub.configButton(p,"trashClear",647,103,102,"清空",()->{ trash.set().accept(List.of()); save.run(); });
        boolean hot=hub.target("editClose",765,98,46,46,close);
        X.at(p,788,121,22,hot?ON:INK);
        p.label("点击分类展开，勾选方框可整类选择。",259,158,16,SUB);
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
            p.text(node.label(),x+44,y+18,17,full?BLUE:INK,node.group(),false);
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
        p.label("整组丢弃，钻石装备有三种及以上附魔时保留。",259,footer,16,0x934622);
        if(rows.size()>LIMIT) {
            int track=GAP*LIMIT-4,thumb=Math.max(22,track*LIMIT/rows.size());
            int y=TOP+(track-thumb)*offset/(rows.size()-LIMIT);
            p.fill(round(806,TOP,5,track,3),alpha(INK,20));
            p.fill(round(806,y,5,thumb,3),alpha(ON,151));
            if(offset>0) hub.configButton(p,"trashPrev",609,footer-18,89,"上一页",()->scroll(-LIMIT));
            if(offset+LIMIT<rows.size()) hub.configButton(p,"trashNext",708,footer-18,89,"下一页",()->scroll(LIMIT));
        }
    }
}
