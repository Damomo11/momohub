package dev.momohub.ui;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.List;
import dev.momohub.store.StoreAmount;
import static dev.momohub.ui.Pen.*;

public final class StorePanel {
    public static final int X=28,Y=172,CW=178,CH=73,COLS=4,ROWS=6;
    public static final String[] CATEGORIES={"全部","建筑","装饰","红石","装备","工具","食物","材料","其他"};
    private static final int INK=0x193456,SUB=0x506B89,BLUE=0x2864AF,ON=0x1979CD;
    public record Tile(String name,int count,int remaining,int durability) {}
    public record State(boolean deposit,int category,int offset,int size,int barrels,int selected,
                        List<Tile> tiles,Tile detail,int stock,int player,StoreAmount amounts,int amount,
                        int focus,String status,boolean busy,boolean showBoxes,int marked,int batchSize,
                        String limit) {}
    public static int tile(int x,int y) {
        if(x<X || x>=X+COLS*CW || y<Y || y>=Y+ROWS*CH) return -1;
        return (y-Y)/CH*COLS+(x-X)/CW;
    }
    private static void button(Pen p,String label,int x,int y,int w,int h,boolean active,boolean enabled) {
        p.fill(round(x,y,w,h,13),active?(enabled?BLUE:0xA4B8CD):0xFFFFFF);
        p.center(label,x+w/2,y+h/2-1,h>50?21:18,active?0xFFFFFF:enabled?BLUE:SUB);
    }
    private static void textInput(Pen p,LineEdit edit,int x,int y,int w,String hint,boolean focused) {
        int shift=edit.offset(w,Pen::inputWidth);
        Shape old=p.g.getClip();
        p.g.clipRect(x,y-17,w,34);
        if(focused && !edit.selected().isEmpty()) {
            int a=Pen.inputWidth(edit.text().substring(0,edit.left()));
            p.fill(round(x+a-shift,y-12,Pen.inputWidth(edit.selected()),25,2),0xC1E0FB);
        }
        if(edit.text().isEmpty() && !focused) p.label(hint,x,y,18,SUB);
        else {
            p.g.setFont(INPUT_FONT);
            p.g.setColor(col(INK));
            p.g.drawString(edit.text(),x-shift,y+6);
        }
        p.g.setClip(old);
    }
    public static int textWidth(String text) { return Pen.inputWidth(text); }
    public static int caret(LineEdit edit,int width) {
        return Pen.inputWidth(edit.text().substring(0,edit.caret()))-edit.offset(width,Pen::inputWidth);
    }

    public static BufferedImage background(int width,int height) {
        var canvas=new BufferedImage(width,height,BufferedImage.TYPE_INT_ARGB);
        Pen p=new Pen(canvas);
        p.g.scale(canvas.getWidth()/1060.0,canvas.getHeight()/682.0);
        p.g.clip(round(0,0,1060,682,26));
        Art.backdrop(p);
        p.fill(round(0,0,1060,682,26),alpha(0xDDEEFF,45));
        p.fill(round(14,14,746,654,21),new GradientPaint(0,14,alpha(0xFFFFFF,240),0,660,alpha(0xE6F2FF,232)));
        Art.pie(p,38,33,51);
        p.title("木桶仓库",103,57,27,INK);
        p.fill(round(301,34,166,48,16),0xDFEBF9);
        p.fill(oval(998,20,43,43),alpha(0xFFFFFF,230));
        Glyph.X.at(p,1019,42,24,INK);
        p.fill(round(778,189,266,479,21),new GradientPaint(0,189,alpha(0xFAFDFF,237),0,660,alpha(0xE9F4FF,244)));
        p.g.dispose();
        return canvas;
    }
    public static Rectangle paintFooter(BufferedImage canvas,BufferedImage background,State state) {
        double x=canvas.getWidth()/1060.0,y=canvas.getHeight()/682.0;
        Rectangle region=new java.awt.geom.Rectangle2D.Double(24*x,614*y,730*x,46*y).getBounds();
        Pen p=new Pen(canvas);
        p.g.setClip(region);
        p.g.setComposite(AlphaComposite.Src);
        p.g.drawImage(background,0,0,null);
        p.g.setComposite(AlphaComposite.SrcOver);
        p.g.scale(x,y);
        footer(p,state);
        p.g.dispose();
        return region;
    }

    private static void footer(Pen p,State s) {
        p.label(s.barrels+" 个木桶   ·   "+s.size+" 种物品",39,637,17,SUB);
        p.text(p.fit(s.status,296,16,true),412,637,16,BLUE,true,true);
        if(s.deposit) {
            p.center("已选 "+s.batchSize+" 种",615,637,17,BLUE);
            p.center("清空",705,637,17,SUB);
        } else {
            p.fill(round(583,626,22,22,6),s.showBoxes?ON:0xFFFFFF);
            p.line(round(583,626,22,22,6),alpha(ON,128),1);
            if(s.showBoxes) Glyph.CHECK.at(p,594,637,17,0xFFFFFF);
            p.title("显示潜影盒",616,636,18,INK);
        }
    }

    public static void paint(BufferedImage canvas,BufferedImage background,State s,LineEdit query,LineEdit amount) {
        int[] pixels=((DataBufferInt)canvas.getRaster().getDataBuffer()).getData();
        System.arraycopy(((DataBufferInt)background.getRaster().getDataBuffer()).getData(),0,pixels,0,pixels.length);
        Pen p=new Pen(canvas);
        p.g.scale(canvas.getWidth()/1060.0,canvas.getHeight()/682.0);
        button(p,"取出",304,37,80,42,!s.deposit,true);
        button(p,"存入",384,37,80,42,s.deposit,true);
        p.fill(round(484,34,251,48,18),0xFFFFFF);
        p.line(round(484,34,251,48,18),alpha(ON,s.focus==1?200:54),1.4);
        Glyph.SEARCH.at(p,509,58,21,SUB);
        textInput(p,query,531,58,162,"搜索物品",s.focus==1);
        if(!query.text().isEmpty()) Glyph.X.at(p,712,58,17,BLUE);
        for(int i=0;i<CATEGORIES.length;i++) {
            int x=34+i*78;
            if(i==s.category) p.fill(round(x,108,69,39,17),BLUE);
            p.text(CATEGORIES[i],x+34,127,18,i==s.category?0xFFFFFF:SUB,i==s.category,true);
        }
        for(int i=0;i<s.tiles.size();i++) {
            var t=s.tiles.get(i);
            int x=X+i%COLS*CW,y=Y+i/COLS*CH;
            boolean marked=(s.marked&(1<<i))!=0;
            boolean chosen=s.selected==i || marked;
            var box=round(x+4,y+3,CW-8,CH-7,12);
            p.fill(box,chosen?col(0xD9EBFF):alpha(0xFFFFFF,202));
            p.line(box,alpha(ON,chosen?225:22),chosen?2:1);
            p.title(p.fit(t.name,104,17,true),x+58,y+23,17,INK);
            p.label("× "+t.count,x+58,y+47,17,BLUE);
            if(marked) {
                p.fill(oval(x+145,y+37,21,21),ON);
                Glyph.CHECK.at(p,x+155,y+47,14,0xFFFFFF);
            }
            if(t.durability>0) {
                p.fill(round(x+12,y+55,37,4,2),0xD3DFEC);
                p.fill(round(x+12,y+55,37.0*t.remaining/t.durability,4,2),t.remaining*4<t.durability?0xDC796E:0x42B994);
            }
        }
        if(s.tiles.isEmpty()) p.center(s.busy?"正在读取木桶":!query.text().isEmpty()?"没有匹配的物品":
            s.deposit?"背包中没有可存物品":"暂无库存",386,375,22,SUB);
        int extra=(s.size+3)/4-ROWS;
        if(extra>0) {
            int h=Math.max(30,424*ROWS/(extra+ROWS));
            p.fill(round(744,Y+5,5,424,3),0xD5E2F0);
            p.fill(round(744,Y+5+(424-h)*s.offset/extra,5,h,3),0x75A3D4);
        }
        footer(p,s);

        if(s.detail!=null) {
            var d=s.detail;
            p.fill(round(866,212,90,90,24),0xFFFFFF);
            p.center(p.fit(d.name,230,22,true),911,328,22,INK);
            if(d.durability>0) p.text("耐久  "+d.remaining+" / "+d.durability,911,360,17,SUB,false,true);
            else if(!s.limit.isEmpty()) p.text(s.limit,911,360,16,SUB,false,true);
            p.center("库存",851,403,17,SUB); p.center("背包",971,403,17,SUB);
            p.center(""+s.stock,851,435,24,INK); p.center(""+s.player,971,435,24,INK);
            p.fill(round(910,392,1,55,0),0xC3D4E9);
            p.fill(round(798,473,226,47,12),0xFFFFFF);
            p.center("−",823,495,24,BLUE); p.center("+",999,495,24,BLUE);
            if(s.focus==2) textInput(p,amount,866,496,90,"",true);
            else p.center(""+s.amount,911,495,21,INK);
            if(s.amounts.boxes()>0) {
                button(p,"一组",798,531,70,41,false,s.amounts.singles()>0);
                button(p,"一盒",876,531,70,41,false,true);
                button(p,"全部",954,531,70,41,false,true);
            } else {
                button(p,"一组",798,531,108,41,false,true);
                button(p,"全部",916,531,108,41,false,true);
            }
        } else {
            Glyph.GRID.at(p,911,336,55,BLUE);
            p.center(s.busy?"同步中":"选择物品",911,403,23,INK);
        }
        int whole=s.amounts.whole(s.amount);
        String label=s.busy?"停止":s.deposit && s.batchSize>1?"存入 "+s.batchSize+" 种物品":
            s.detail!=null && s.amounts.maximum()==0?(s.deposit?"木桶已满":s.limit.isEmpty()?"背包已满":s.limit):
            whole>0 && s.amounts.allowed(s.amount)?"取出 "+whole+" 盒"+(s.amount==whole*s.amounts.perBox()?" · "+s.amount:" + "+(s.amount-whole*s.amounts.perBox())):
            s.detail!=null && !s.amounts.allowed(s.amount)?(s.amount>s.amounts.maximum()?"最多 "+s.amounts.maximum():"余量无法取出"):
            (s.deposit?"存入":"取出")+(s.detail==null?"":"  × "+s.amount);
        button(p,label,798,590,226,56,true,s.busy || s.amounts.allowed(s.amount) || s.batchSize>1);
        p.g.dispose();
    }
}
