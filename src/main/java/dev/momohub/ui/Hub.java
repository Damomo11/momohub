package dev.momohub.ui;

import dev.momohub.*;
import dev.momohub.update.Mirror;
import dev.momohub.update.Updates;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import static dev.momohub.ui.Pen.*;
import static dev.momohub.ui.Glyph.*;
import static dev.momohub.update.Updates.Phase.*;
import dev.momohub.ui.ConfigForm.*;
import dev.momohub.ui.ConfigForm.Choice;

/** Shared UI for every platform adapter. Coordinates are in design pixels. */
public final class Hub {
    public static final int WIDTH=1060, HEIGHT=682, PAD=30;
    public static final int CANVAS_W=WIDTH+PAD*2, CANVAS_H=HEIGHT+PAD*2;
    private static final int INK=0x193456, SUB=0x405879, MUTED=0x627996, ACCENT=0x2864AF,
        BASE=0xF6FAFF, ON=0x1776C5, GOLD=0xD58724;
    private static final BuildInfo BUILD=BuildInfo.CURRENT;
    private static final String PROJECT_URL="https://github.com/"+BUILD.repository();
    private static final String[] FILTERS={"全部","自动化","辅助","探索","收藏","已开启","隐藏"};
    private static final int HIDDEN=6, VISIBLE_ROWS=5, TRACK_TOP=221, TRACK_HEIGHT=366;
    private record Target(String id, Rectangle rect, Runnable action, Runnable secondary) {}
    private final List<Target> controls=new ArrayList<>();
    private final Preferences prefs;
    private final PluginPanel plugins;
    private final Updates updates;
    private final Runnable close;
    private final java.util.function.Consumer<String> clipboard;
    private String copiedLink="";
    private long copiedUntil;
    private final Map<String,Runnable> panels=new HashMap<>();
    private final Map<String,ConfigForm> forms=new HashMap<>();
    private Updates.State status;
    private boolean searching, choosing, saveError, dirty=true;
    private int page,filter;
    private String query="",hover="",focus="",recording="",warning="";
    private Feature detail;
    private Feature formFeature;
    private int section,formOffset,listOffset;
    private int listIndex=-1;
    private Integer clickX;
    private Row editor;
    private final VaultTrashPanel trashPanel=new VaultTrashPanel();
    public record ItemIcon(String id,int x,int y) {}
    public List<ItemIcon> itemIcons() { return editor instanceof Trash?trashPanel.icons:List.of(); }
    private Numeric slider;
    private String editError="",editingId="";
    private final LineEdit line=new LineEdit();
    private int inputX,caretX,caretY;
    private boolean selecting,doubleClick,shiftClick;
    public boolean caretVisible() { return typing() && line.visible() && context==null; }
    public int caretX() { return caretX; }
    public int caretY() { return caretY; }
    private boolean inline() { return editor instanceof Text || editor instanceof Numeric; }
    private boolean modalEditor() { return editor!=null && !inline(); }
    private void point(int x,boolean shift) {
        line.point(x-inputX,shift,Pen::inputWidth);
        dirty=true;
    }
    private void change() {
        if(pluginInput()) plugins.input(line.text());
        else if(searching) query=line.text();
        if(editor instanceof Trial) listOffset=0;
        editError="";
        dirty=true;
    }
    public void cursor(int direction,boolean shift,boolean word) {
        line.move(direction,shift,word); dirty=true;
    }
    public String copy() { return line.selected(); }
    public void cut() { if(!line.selected().isEmpty()) { line.insert("",1024); change(); } }
    public void undo(boolean reverse) { line.undo(reverse); change(); }
    public void erase(boolean forward,boolean word) { line.remove(forward,word); change(); }
    private void input(Pen p,int x,int cy,int width,String placeholder) {
        Shape clip=p.g.getClip();
        p.g.clipRect(x-1,cy-16,width+2,32);
        inputX=x;
        int left=x-line.offset(width,Pen::inputWidth);
        String value=line.text();
        if(line.left()!=line.right()) {
            int start=left+Pen.inputWidth(value.substring(0,line.left()));
            int end=left+Pen.inputWidth(value.substring(0,line.right()));
            p.fill(round(start,cy-12,end-start,24,3),alpha(ON,58));
        }
        if(value.isEmpty() && !placeholder.isEmpty()) p.label(placeholder,x+3,cy,17,MUTED);
        p.g.setFont(Pen.INPUT_FONT);
        p.g.setColor(col(INK));
        var fm=p.g.getFontMetrics();
        p.g.drawString(value,left,cy+(fm.getAscent()-fm.getDescent())/2);
        caretX=left+Pen.inputWidth(value.substring(0,line.caret()));
        caretY=cy;
        p.g.setClip(clip);
    }
    private boolean paintedSoulActive;
    private String paintedSoulUnavailable;
    private boolean soulChanged() {
        return paintedSoulActive!=prefs.active("soul") || !Objects.equals(paintedSoulUnavailable,prefs.soulUnavailable);
    }
    private boolean paintedCarpetActive;
    private String paintedCarpetUnavailable;
    private BufferedImage lastFrame,scene;
    private java.awt.geom.Area damage;
    private List<Feature> shown=List.of();
    private int firstRow,maxRow,previousFilter=-1,thumbGrab=-1;
    private double moduleWheel;
    private String previousQuery="";

    public Hub(Preferences prefs, Updates updates, Runnable close) {
        this(prefs,updates,close,text->{});
    }

    public Hub(Preferences prefs, Updates updates, Runnable close,java.util.function.Consumer<String> clipboard) {
        this.clipboard=clipboard;
        this.prefs=prefs;
        plugins=new PluginPanel(this,prefs);
        this.updates=updates;
        this.close=close;
        for(Feature f:Feature.ALL) if(f.hasForm()) bindForm(f.id(),form(f.id(),prefs));
    }

    public void openPlugin(String id) {
        page=2;
        plugins.open(id);
        dirty=true;
    }
    private static ConfigForm form(String id, Preferences p) {
        return switch(id) {
            case "carpet" -> CarpetForm.create(p.carpetOptions());
            case "ghast" -> GhastForm.create(p.ghastOptions());
            case "players" -> PlayerForm.create(p.players);
            case "trident","beacon" -> new ConfigForm(List.of(
                new Section("使用与按键",List.of(new Key("启动或停止",id)))));
            case "trade" -> TradeForm.create(p.tradeOptions());
            case "vault" -> VaultForm.create(p.vaultOptions(),p.calculateVaultPath,p.clearVaultPath);
            case "soul" -> SoulForm.create(p.soulOptions());
            case "crossbow" -> CrossbowForm.create(p.crossbowOptions());
            case "reply" -> ReplyForm.create(p);
            case "store" -> new ConfigForm(List.of(
                new Section("仓库",List.of(
                    new Toggle("Servux 同步",()->p.store.servux,v->p.store.servux=v),
                    new Toggle("快捷潜影盒",()->p.store.quickShulker,v->p.store.quickShulker=v),
                    new Toggle("坐垫 / 地毯移动",()->p.store.cushion,v->p.store.cushion=v),
                    new Numeric("同步半径","格",1,128,1,true,()->p.store.radius,v->p.store.radius=v,
                        new Action("开始同步",p.syncStore)),
                    new Actions("右键已扫描的木桶，自动打开库存页面",List.of()))),
                new Section("交互距离",()->List.of(
                    new Toggle("自动读取 · "+p.storeReach.get(),()->p.store.autoReach,v->p.store.autoReach=v),
                    new Numeric("手动距离","格",1,64,1,true,()->p.store.reach,v->{p.store.reach=v;p.store.autoReach=false;}))),
                new Section("示例建造",()->List.of(
                    new Numeric("试放上限","格",2,64,1,true,()->p.store.probeLimit,v->p.store.probeLimit=v),
                    new Actions("竖直圆环 · "+p.storePlan.get(),List.of(new Action("开始建造",p.buildStore))),
                    new Actions("站在圆心，面朝通道方向，移动或打开菜单停止",List.of()))),
                new Section("按键",List.of(new Key("启动或停止","store")))));
            default -> throw new IllegalArgumentException(id);
        };
    }

    private static List<Row> general(Preferences p) {
        return List.of(new Key("打开菜单","hub"),
            new Toggle("按键提示",()->p.feedback,v->p.feedback=v),
            new Numeric("界面缩放","%",75,100,1,true,()->p.scale,v->p.scale=v),
            new Choice("功能尺寸",List.of("紧凑","标准","宽松"),()->p.size,v->p.size=v),
            new Actions("模块排序",List.of(new Action("恢复默认",p::resetOrder))));
    }

    private record ResetArea(Rectangle bounds,Runnable reset,boolean confirm,Feature module) {
        ResetArea(Rectangle bounds,Runnable reset,boolean confirm) {
            this(bounds,reset,confirm,null);
        }
    }
    private final List<ResetArea> resets=new ArrayList<>();
    private ResetArea context;
    private boolean confirming;
    private int menuX,menuY,settingsTab;
    private void moduleArea(Feature f,Rectangle bounds) {
        resets.add(new ResetArea(bounds,()->{
            prefs.resetModule(f.id());
            if(f.hasForm()) forms.put(f.id(),form(f.id(),prefs));
        },f.id().equals("reply") && !prefs.replyOptions().rules.isEmpty(),f));
    }

    private void resetRow(Row row,int index,boolean right) {
        if(row instanceof Key k) prefs.shortcuts.remove(k.binding());
        else {
            Preferences fresh=new Preferences();
            // Reset individual fields to a blank rule. Only a module reset restores the example.
            if(formFeature!=null && formFeature.id().equals("reply"))
                fresh.replyOptions().rules=List.of(new dev.momohub.reply.ReplyRule());
            List<Row> defaults=formFeature==null ? general(fresh)
                : form(formFeature.id(),fresh).sections().get(section).rows();
            if(index<defaults.size()) {
                Row original=defaults.get(index);
                if(original instanceof Pair pair) original=right?pair.right():pair.left();
                ConfigForm.reset(row,original);
            }
        }
    }

    private void contextMenu(Pen p) {
        controls.clear();
        target("dismiss",-PAD,-PAD,CANVAS_W,CANVAS_H,()->context=null);
        int x=menuX,y=menuY;
        Feature module=context.module;
        int height=module==null?50:96;
        for(int d=2;d<=10;d+=2) p.fill(round(x-d,y+3-d,148+d*2,height+d*2,14+d),alpha(INK,10));
        p.fill(round(x,y,148,height,13),0xFFFFFF);
        boolean hot=target("resetMenu",x,y,148,50,()->{
            if(context.confirm && !confirming) { confirming=true; return; }
            context.reset.run();
            context=null;
            save();
        });
        if(hot) p.fill(round(x+4,y+4,140,42,10),alpha(ON,22));
        RELOAD.at(p,x+24,y+25,18,ACCENT);
        p.label(confirming?"确认重置":"重置",x+47,y+25,18,confirming?0xB34056:INK);
        if(module!=null) {
            boolean hidden=prefs.hiddenModules.contains(module.id());
            rule(p,x+12,y+49,124);
            boolean highlight=target("hideMenu",x,y+50,148,46,()->{
                if(hidden) prefs.hiddenModules.remove(module.id());
                else prefs.hiddenModules.add(module.id());
                context=null;
                formFeature=null;
                save();
            });
            if(highlight) p.fill(round(x+4,y+51,140,41,10),alpha(ON,22));
            (hidden?EYE:HIDE).at(p,x+24,y+71,19,ACCENT);
            p.label(hidden?"取消隐藏":"隐藏",x+47,y+71,18,INK);
        }
    }

    public void bindForm(String id,ConfigForm form) {
        if(Feature.ALL.stream().noneMatch(f->f.id().equals(id) && !f.toggleOnly())) throw new IllegalArgumentException(id);
        if(forms.putIfAbsent(id,Objects.requireNonNull(form))!=null) throw new IllegalStateException(id);
        dirty=true;
    }

    public void bind(String id,Runnable openPanel) {
        if(Feature.ALL.stream().noneMatch(f->f.id().equals(id))) throw new IllegalArgumentException(id);
        if(panels.putIfAbsent(id,Objects.requireNonNull(openPanel))!=null) throw new IllegalStateException(id);
        dirty=true;
    }
    private void open(Feature feature) {
        searching=false;
        if(feature.toggleOnly()) { toggle(feature); return; }
        Runnable action=panels.get(feature.id());
        if(action!=null) { detail=null; action.run(); }
        else if(forms.containsKey(feature.id())) {
            formFeature=feature;
            detail=null;
            selectSection(0);
        } else detail=feature;
    }
    public boolean needsPaint() {
        return dirty || copyExpired() || (page==2 && plugins.changed()) || soulChanged() || damage!=null || status!=updates.state()
            || paintedCarpetActive!=prefs.carpetActive || !Objects.equals(paintedCarpetUnavailable,prefs.carpetUnavailable);
    }
    void pluginReset(int x,int y,int w,Runnable reset) {
        resets.add(new ResetArea(new Rectangle(x,y-22,w,44),reset,false));
    }
    void pluginFocus(String text,int x) {
        if(!searching) line.reset(text,false);
        searching=true;
        focus="";
        inputX=x+14;
        if(clickX!=null) {
            point(clickX,shiftClick);
            if(doubleClick) line.selectAll();
            selecting=true;
        }
        dirty=true;
    }
    void pluginField(Pen p,String text,String placeholder,int x,int y,int width) {
        boolean hot=target("search",x,y-20,width,40,()->pluginFocus(text,x));
        p.fill(round(x,y-20,width,40,15),alpha(0xFFFFFF,200));
        p.line(round(x,y-20,width,40,15),alpha(ON,searching?190:hot?130:48),1.3);
        if(searching) input(p,x+14,y,width-28,placeholder);
        else p.label(text.isEmpty()?placeholder:p.fit(text,width-26,17,false),x+14,y,17,text.isEmpty()?MUTED:INK);
    }
    private Runnable systemInput;
    public void enableSystemInput(Runnable open) { systemInput=open; }
    public String inputText() { return line.text(); }
    void searchSystemInput(Pen p,String text) {
        if(systemInput!=null) configButton(p,"search",645,224,83,"中文输入",()->{
            pluginFocus(text,55);
            systemInput.run();
        });
    }
    int searchWidth() { return systemInput==null?684:579; }
    public boolean pluginInput() { return page==2 && searching; }
    public boolean editingText() {
        return editor instanceof Numeric || editor instanceof TextList || editor instanceof Text || editor instanceof Trial;
    }
    public boolean typing() { return searching || editingText(); }
    public boolean contextOpen() { return context!=null; }
    public boolean recording() { return !recording.isEmpty(); }
    public boolean overInput() { return hover.equals("search") || hover.equals("configInput") || hover.startsWith("input"); }
    public boolean overControl() { return !hover.isEmpty() && !hover.equals("scrim") && !hover.equals("panel"); }
    private boolean hot(String id) { return id.equals(focus.isEmpty()?hover:focus); }
    boolean target(String id,int x,int y,int w,int h,Runnable action) {
        return target(id,x,y,w,h,action,null);
    }
    private boolean target(String id,int x,int y,int w,int h,Runnable action,Runnable secondary) {
        controls.add(new Target(id,new Rectangle(x,y,w,h),action,secondary));
        return hot(id);
    }
    private Target find(int x,int y) {
        for(Target t:controls.reversed()) if(t.rect.contains(x,y)) return t;
        return null;
    }
    private record Drag(Feature feature, int startX, int startY, Rectangle source) {}
    private boolean onGrip(int index,int x,int y) {
        if(index<0) return false;
        Rectangle r=slot(index);
        return Math.abs(x-(r.x+21))<=15 && Math.abs(y-(r.y+r.height/2))<=20;
    }
    private Drag press;
    private int pointerX,pointerY;
    private boolean dragging;
    private static final int ROW_W=341, COL=354;

    private Rectangle slot(int i) {
        if(shown.size()>8) {
            int height=70+3*prefs.size;
            return new Rectangle(52+(i%2)*COL,405+(i/2-2)*height-height/2,ROW_W,height);
        }
        int h=80+6*prefs.size;
        return new Rectangle(52+(i%2)*COL,398+(i/2-2)*h,ROW_W,h);
    }
    private int atSlot(int x,int y) {
        for(int i=0;i<shown.size();i++) if(slot(i).contains(x,y)) return i;
        return -1;
    }
    public boolean holding() { return thumbGrab>=0 || press!=null || slider!=null || plugins.holding(); }
    public boolean snowVisible() {
        return context==null && detail==null && editor==null && !choosing && !recording() && !dragging && !saveError;
    }
    public boolean overGrip() {
        return press!=null || (formFeature==null && detail==null && shown.stream().anyMatch(f->f.id().equals(hover)) && gripHover);
    }
    private boolean gripHover;
    public void cancelDrag() {
        thumbGrab=-1;
        plugins.release();
        selecting=false;
        if(slider!=null) { slider=null; save(); dirty=true; }
        if(press==null) return;
        press=null;
        dragging=false;
        hover="";
        dirty=true;
    }
    public boolean drag(int x,int y,int button) {
        if(plugins.holding()) { plugins.drag(y);dirty=true;return true; }
        return button==0 && drag(x,y);
    }
    public boolean drag(int x,int y) {
        if(thumbGrab>=0) {
            int travel=TRACK_HEIGHT-thumbHeight();
            setFirstRow((int)Math.round((y-TRACK_TOP-thumbGrab)*(double)maxRow/travel));
            return true;
        }
        if(selecting && typing()) { point(x,true); return true; }
        if(slider!=null) {
            setSlider(x);
            return true;
        }
        if(press==null) return false;
        int dx=x-press.startX,dy=y-press.startY;
        if(!dragging && dx*dx+dy*dy<49) return true;
        if(dragging && x==pointerX && y==pointerY) return true;
        if(!dragging) dirty=true;
        else {
            int previous=atSlot(pointerX,pointerY),next=atSlot(x,y);
            damage(floatingBounds(),20);
            if(previous!=next) {
                if(previous>=0) damage(slot(previous),4);
                if(next>=0) damage(slot(next),4);
            }
        }
        dragging=true;
        pointerX=x;
        pointerY=y;
        damage(floatingBounds(),20);
        return true;
    }
    private void damage(Rectangle bounds,int margin) {
        bounds.grow(margin,margin);
        if(damage==null) damage=new java.awt.geom.Area();
        damage.add(new java.awt.geom.Area(bounds));
    }
    public boolean release(int x,int y,int button) {
        if(thumbGrab>=0 && button==0) {
            drag(x,y);
            thumbGrab=-1;
            return true;
        }
        if(plugins.release(button)) return true;
        if(selecting && button==0) { selecting=false; return true; }
        if(slider!=null && button==0) {
            setSlider(x);
            slider=null;
            save();
            return true;
        }
        if(press==null || button!=0) return false;
        drag(x,y);
        Feature from=press.feature;
        int target=atSlot(x,y);
        if(dragging && target>=0 && shown.get(target)!=from) {
            prefs.swap(from,shown.get(target));
            save();
        }
        cancelDrag();
        return true;
    }
    private Rectangle floatingBounds() {
        Rectangle src=press.source;
        int x=Math.clamp(src.x+pointerX-press.startX,12,WIDTH-ROW_W-12);
        int y=Math.clamp(src.y+pointerY-press.startY,9,HEIGHT-src.height-9);
        return new Rectangle(x,y,ROW_W,src.height);
    }
    private void floating(Pen p) {
        Rectangle src=floatingBounds();
        int x=src.x,y=src.y,cy=y+src.height/2;
        for(int i=2;i<14;i+=2) p.fill(round(x-i,y+9-i/2,ROW_W+i*2,src.height-10+i,14+i/2),alpha(0x213F74,13));
        p.fill(round(x,y+5,ROW_W,src.height-10,14),0xFFFFFF);
        p.line(round(x,y+5,ROW_W,src.height-10,14),alpha(ON,138),1.6);
        drawRow(p,press.feature,x,cy,false);
    }

    public void move(int x,int y) {
        if(holding()) return;
        int index=atSlot(x,y);
        gripHover=onGrip(index,x,y);
        Target item=find(x,y);
        String next=item==null?"":item.id;
        if(hover.equals(next)) return;
        for(Target t:controls) {
            if(t.id.equals(hover)||t.id.equals(next)||t.id.equals(focus)) {
                if(t.id.equals("scrim")||t.id.equals("panel")) continue;
                damage(new Rectangle(t.rect),12);
            }
        }
        hover=next;
        focus="";
    }
    public boolean click(int x,int y,int button) { return click(x,y,button,false,false); }
    public boolean click(int x,int y,int button,boolean twice,boolean shift) {
        doubleClick=twice;
        shiftClick=shift;
        if(holding()) return true;
        if(page==2 && context==null && !recording() && editor==null && plugins.press(x,y,button)) {
            dirty=true;
            return true;
        }
        Target t=find(x,y);
        if(button!=0 && button!=1) return false;
        if(context!=null) {
            if(button==0 && t!=null && (t.id.equals("resetMenu") || t.id.equals("hideMenu"))) t.action.run();
            else context=null;
            dirty=true;
            return true;
        }
        if(button==1 && !modalEditor() && !choosing && !recording()) {
            for(var area:resets) if(area.bounds.contains(x,y)) {
                editor=null; searching=false; selecting=false; focus="";
                context=area;
                menuX=Math.clamp(x,40,603);
                menuY=Math.clamp(y,80,area.module==null?542:496);
                confirming=false;
                dirty=true;
                return true;
            }
            return false;
        }
        if(inline() && (t==null || !t.id.equals(editingId))) {
            commitEditor();
            dirty=true;
            if(inline()) return true;
        }
        if(searching && (t==null||!t.id.equals("search"))) {searching=false;dirty=true;}
        focus="";
        if(button==0 && moduleListOpen() && maxRow>0 && x>=748 && x<769 && y>=TRACK_TOP && y<TRACK_TOP+TRACK_HEIGHT) {
            int position=y-thumbTop();
            thumbGrab=position>=0 && position<thumbHeight()?position:thumbHeight()/2;
            return drag(x,y);
        }
        if(t==null) return false;
        if(button==0 && context==null && page==0 && formFeature==null && detail==null && !recording() && !choosing) {
            int index=atSlot(x,y);
            if(onGrip(index,x,y) && shown.get(index).id().equals(t.id)) {
                press=new Drag(shown.get(index),x,y,slot(index));
                return true;
            }
        }
        Runnable action=button==0?t.action:t.secondary;
        if(action==null) return false;
        clickX=x;
        try { action.run(); }
        finally { clickX=null; }
        dirty=true;
        return true;
    }
    public void search() {
        if(formFeature!=null||detail!=null||choosing||recording()||context!=null||editor!=null) return;
        if(page==2) { plugins.focus();return; }
        page=0;
        if(!searching) line.reset(query,false);
        searching=true;
        focus="";
        if(clickX!=null) {
            inputX=572;
            point(clickX,shiftClick);
            if(doubleClick) line.selectAll();
            selecting=true;
        }
        dirty=true;
    }
    public void type(String text) {
        if(!typing()) return;
        if(editor instanceof Numeric) {
            text=text.replaceAll("[^0-9.,+-]","");
            if(text.isEmpty()) return;
        }
        line.insert(text,pluginInput()?200:searching?24:1024);
        change();
    }
    public void backspace() { erase(false,false); }
    public boolean selectAll() {
        if(!typing()) return false;
        line.selectAll();
        dirty=true;
        return true;
    }
    public void escape() {
        if(context!=null) context=null;
        else if(holding()) cancelDrag();
        else if(recording()) recording="";
        else if(editor!=null) { editor=null; selecting=false; }
        else if(choosing) choosing=false;
        else if(detail!=null) detail=null;
        else if(formFeature!=null) formFeature=null;
        else if(pluginInput()) searching=false;
        else if(page==2 && plugins.back()) {}
        else if(searching || (page==0&&!query.isEmpty())) {query="";searching=false;}
        else close.run();
        focus="";
        dirty=true;
    }
    public void tab(int delta) {
        if(inline()) { commitEditor(); dirty=true; if(inline()) return; }
        List<String> ids=controls.stream().map(Target::id)
            .filter(id->!id.equals("panel")&&!id.equals("scrim")&&!id.equals("dismiss")).toList();
        if(ids.isEmpty()) return;
        int i=ids.indexOf(focus);
        focus=ids.get(i<0?(delta>0?0:ids.size()-1):Math.floorMod(i+delta,ids.size()));
        if(focus.equals("search") && !searching) line.reset(query,false);
        searching=focus.equals("search");
        dirty=true;
    }
    public void enter() {
        if(context!=null && focus.isEmpty()) focus="resetMenu";
        if(typing() && editor!=null && (focus.isEmpty()||focus.equals("configInput"))) commitEditor();
        else if(pluginInput()) { searching=false;plugins.submit(); }
        else if(searching && !shown.isEmpty()) open(shown.getFirst());
        else for(Target t:controls) if(t.id.equals(focus)&&t.action!=null) {t.action.run();break;}
        focus="";
        dirty=true;
    }
    public void arrow(int delta) {
        if(editor!=null) tab(delta);
        else if(formFeature!=null) {
            selectSection(Math.floorMod(section+delta,forms.get(formFeature.id()).sections().size()));
        } else if(detail!=null) {
            var pages=shown.stream().filter(this::hasDetails).toList();
            detail=pages.get(Math.floorMod(pages.indexOf(detail)+delta,pages.size()));
        }
        else if(page==0&&!searching) filter=Math.floorMod(filter+delta,FILTERS.length);
        else tab(delta);
        dirty=true;
    }
    private void save() { saveError=!prefs.save(); }
    private void favorite(Feature item) {
        if(!prefs.favorites.remove(item.id())) prefs.favorites.add(item.id());
        if(filter==4&&!prefs.favorites.contains(item.id())) detail=null;
        save();
    }
    private void toggle(Feature f) {
        if(prefs.unavailable(f.id())!=null) { open(f); return; }
        if(!prefs.toggle(f.id())&&filter==5) detail=null;
        save();
    }
    private boolean included(Feature item) {
        if(prefs.hiddenModules.contains(item.id())!=(filter==HIDDEN)) return false;
        return item.matches(query) && switch(filter) {
            case 0,HIDDEN -> true;
            case 4 -> prefs.favorites.contains(item.id());
            case 5 -> prefs.active(item.id());
            default -> item.group().ordinal()+1==filter;
        };
    }

    private String name(String id) {
        if(Preferences.ACTIONS.containsKey(id)) return Preferences.ACTIONS.get(id);
        if(id.startsWith("plugin.") && prefs.plugins!=null) {
            var entry=prefs.plugins.installed().get(id.substring("plugin.".length()));
            if(entry!=null) return entry.entry().name();
        }
        return Feature.ALL.stream().filter(f->f.id().equals(id)).map(Feature::name).findFirst().orElse("打开 MomoHub");
    }
    void listen(String id) {
        recording=id;
        chordPreview="";
        searching=false;
        warning="";
    }
    private String chordPreview="";
    public void previewKeys(String value) { chordPreview=value; warning=""; dirty=true; }
    public void capture(String combo) {
        if(!recording()||combo==null) return;
        dirty=true;
        if(combo.isEmpty()) {warning="请换一个按键";return;}
        String conflict=prefs.conflict(recording,combo);
        if(conflict!=null) {warning=combo+" 已绑定到 "+name(conflict);return;}
        if(combo.equals("reset")) prefs.shortcuts.remove(recording);
        else prefs.shortcuts.put(recording,combo);
        recording="";
        save();
    }

    private BufferedImage scene(int w,int h) {
        if(scene!=null&&scene.getWidth()==w&&scene.getHeight()==h) return scene;
        scene=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
        Pen p=new Pen(scene);
        p.g.scale(w/(double)CANVAS_W,h/(double)CANVAS_H);
        p.g.translate(PAD,PAD);
        for(int i=1;i<=20;i+=2) p.fill(round(-i,-i*0.65,WIDTH+i*2,HEIGHT+i*2,24+i),alpha(0x030716,12));
        Shape frame=round(0,0,WIDTH,HEIGHT,24);
        p.g.clip(frame);
        Art.backdrop(p);
        Shape sheet=round(30,69,739,532,24);
        for(int i=1;i<=16;i+=3) p.fill(round(30-i,73-i,739+i*2,532+i*2,24+i),alpha(0x16356B,8));
        p.fill(sheet,new GradientPaint(0,69,alpha(0xFFFFFF,238),0,601,alpha(0xEFF7FF,226)));
        p.line(sheet,alpha(0xFFFFFF,210),2);
        p.line(frame,alpha(0xFFFFFF,153),2);
        p.g.dispose();
        return scene;
    }
    public void paint(BufferedImage canvas) {
        if(copyExpired()) { copiedLink=""; dirty=true; }
        controls.clear();
        resets.clear();
        Updates.State next=updates.state();
        Pen p=new Pen(canvas);
        int w=canvas.getWidth(),h=canvas.getHeight();
        if(page==2 && plugins.changed()) dirty=true;
        if(!dirty && !soulChanged() && next==status && canvas==lastFrame && damage!=null &&
            paintedCarpetActive==prefs.carpetActive && Objects.equals(paintedCarpetUnavailable,prefs.carpetUnavailable)) {
            var matrix=java.awt.geom.AffineTransform.getScaleInstance(w/(double)CANVAS_W,h/(double)CANVAS_H);
            matrix.translate(PAD,PAD);
            p.g.clip(matrix.createTransformedShape(damage));
        }
        lastFrame=canvas; status=next; damage=null; dirty=false;
        paintedSoulActive=prefs.active("soul");
        paintedSoulUnavailable=prefs.soulUnavailable;
        paintedCarpetActive=prefs.carpetActive;
        paintedCarpetUnavailable=prefs.carpetUnavailable;
        p.g.setComposite(AlphaComposite.Src);
        p.g.drawImage(scene(w,h),0,0,null);
        p.g.setComposite(AlphaComposite.SrcOver);
        p.g.scale(w/(double)CANVAS_W,h/(double)CANVAS_H);
        p.g.translate(PAD,PAD);
        header(p);
        if(formFeature!=null) configPage(p);
        else if(page==1) settings(p);
        else if(page==2) plugins.paint(p);
        else {
            updateModuleList();
            filters(p);
            if(shown.isEmpty()) empty(p);
            for(int i=0;i<shown.size();i++) card(p,shown.get(i),i);
            if(maxRow>0) {
                p.fill(round(754,TRACK_TOP,6,TRACK_HEIGHT,3),alpha(ACCENT,26));
                p.fill(round(754,thumbTop(),6,thumbHeight(),3),alpha(ON,145));
            }
        }
        if(dragging) floating(p);
        if(saveError) {
            p.fill(round(295,615,210,46,12),0x923951);
            p.center("设置保存失败",400,638,19,0xFFFFFF);
        }
        if(detail!=null) modal(p);
        if(modalEditor()) configEditor(p);
        if(choosing) mirrorMenu(p);
        if(recording()) recorder(p);
        if(context!=null) contextMenu(p);
        p.g.dispose();
    }

    private void header(Pen p) {
        Art.pie(p,52,84,60);
        p.title("MomoHub",119,112,31,INK);
        String[] titles={"功能","设置","插件"};
        Glyph[] icons={GRID,SLIDERS,GLOBE};
        for(int i=0;i<3;i++) {
            int n=i,x=i==0?389:i==2?506:623;
            boolean active=target("page"+i,x,85,106,56,()->{page=n;formFeature=null;searching=false;});
            int c=page==i?ACCENT:active?INK:SUB;
            icons[i].at(p,x+22,114,22,c,i==0&&page==i);
            p.text(titles[i],x+43,113,20,c,page==i,false);
            if(i==page) p.fill(round(x+12,144,70,3,2),ON);
            if(i==1 && (status.phase()==AVAILABLE||status.phase()==STAGED||status.phase()==FAILED))
                p.fill(oval(x+89,94,8,8),status.phase()==STAGED?ON:0xCB5E79);
        }
        rule(p,54,147,690);
        closeButton(p,1013,45);
    }
    private void closeButton(Pen p,int x,int y) {
        boolean active=target("close",x-23,y-23,46,46,()->{if(detail!=null)detail=null;else close.run();});
        if(active||detail==null) p.fill(oval(x-20,y-20,40,40),alpha(0xFFFFFF,active?250:192));
        X.at(p,x,y,22,active?ON:INK);
    }
    private boolean moduleListOpen() {
        return page==0 && formFeature==null && detail==null && !recording() && !choosing && context==null;
    }
    private void updateModuleList() {
        if(filter!=previousFilter || !query.equals(previousQuery)) {
            previousQuery=query;
            previousFilter=filter;
            firstRow=0;
            moduleWheel=0;
        }
        var matches=prefs.ordered().stream().filter(this::included).toList();
        maxRow=Math.max(0,(matches.size()+1)/2-VISIBLE_ROWS);
        firstRow=Math.min(firstRow,maxRow);
        shown=matches.subList(firstRow*2,Math.min(matches.size(),(firstRow+VISIBLE_ROWS)*2));
    }
    private void setFirstRow(int row) {
        int next=Math.clamp(row,0,maxRow);
        if(firstRow==next) return;
        firstRow=next;
        hover=focus="";
        dirty=true;
    }
    private int thumbHeight() {
        return Math.max(30,TRACK_HEIGHT*VISIBLE_ROWS/(maxRow+VISIBLE_ROWS));
    }
    private int thumbTop() {
        return TRACK_TOP+(TRACK_HEIGHT-thumbHeight())*firstRow/maxRow;
    }
    private void filters(Pen p) {
        int[] left={51,112,195,256,317,379,461};
        for(int i=0;i<FILTERS.length;i++) {
            int id=i,x=left[i],w=i==1||i==5?81:60;
            boolean hot=target("filter"+i,x,168,w,40,()->filter=id);
            int c=i==filter?0xFFFFFF:hot?ON:SUB;
            if(i==filter||hot) p.fill(round(x,168,w,40,19),i==filter?col(ACCENT):alpha(ON,18));
            p.text(FILTERS[i],x+w/2,187,17,c,i==filter,true);
        }
        boolean active=target("search",533,168,209,40,this::search);
        p.fill(round(533,168,209,40,20),alpha(0xFFFFFF,189));
        p.line(round(533,168,209,40,20),alpha(ACCENT,searching?200:active?125:50),1.3);
        SEARCH.at(p,554,188,19,SUB);
        if(query.isEmpty()&&!searching) p.label("搜索",574,187,17,MUTED);
        else {
            if(searching) input(p,572,187,128,"");
            else p.label(p.fit(query,128,17,false),572,187,17,INK);
            X.at(p,722,188,16,target("clear",703,168,39,40,()->{query="";line.reset("",false);searching=true;})?ON:SUB);
        }
    }
    private void rule(Pen p,int x,int y,int w) { p.fill(round(x,y,w,1,0),alpha(INK,30)); }
    void toggleSwitch(Pen p,int x,int cy,boolean on,boolean hot) {
        p.fill(round(x,cy-13,47,26,13),on?ON:hot?0x92A8C5:0xB2C3D9);
        p.fill(oval(x+(on?24:4),cy-9.5,19,19),0xFFFFFF);
        if(hot) p.line(round(x-3,cy-16,53,32,16),alpha(ACCENT,116),1.4);
    }
    void shortcut(Pen p,String id,int x,int cy,int w) {
        boolean hot=target("key"+id,x,cy-19,w,38,()->listen(id));
        p.fill(round(x,cy-17,w,34,9),hot?alpha(ON,27):alpha(0xFFFFFF,177));
        String value=prefs.shortcuts.getOrDefault(id,"未绑定");
        p.text(value,x+w/2,cy-1,value.length()>15?14:17,hot?ON:prefs.shortcuts.containsKey(id)?INK:MUTED,false,true);
    }
    private void card(Pen p,Feature f,int i) {
        Rectangle r=slot(i);
        int x=r.x,y=r.y,cy=y+r.height/2;
        moduleArea(f,r);
        boolean active=target(f.id(),x,y,ROW_W,r.height,()->open(f));
        if(!p.g.hitClip(x-3,y-3,ROW_W+6,r.height+6)) {
            rowControls(f,x,cy);
            return;
        }
        boolean source=dragging && press.feature==f;
        boolean drop=dragging && r.contains(pointerX,pointerY);
        boolean on=prefs.active(f.id());
        Shape row=round(x,y+5,ROW_W,r.height-10,13);
        if(source) {
            p.fill(row,alpha(ON,12));
            p.g.setStroke(new BasicStroke(1.6f,0,1,1,new float[]{6,6},0));
            p.g.setColor(alpha(ON,153));
            p.g.draw(row);
            return;
        }
        p.fill(row,on?alpha(0xD2EAFF,232):alpha(0xFFFFFF,active&&!dragging?251:185));
        p.line(row,drop?col(ON):alpha(ON,on?120:active&&!dragging?100:25),drop?3:1.2);
        if(on) p.fill(round(x,cy-17,4,34,2),ON);
        rowControls(f,x,cy);
        drawRow(p,f,x,cy,!dragging);
    }
    private void rowControls(Feature f,int x,int cy) {
        target("key"+f.id(),x+195,cy-23,47,46,()->listen(f.id()));
        target("star"+f.id(),x+242,cy-23,38,46,()->favorite(f));
        target("switch"+f.id(),x+280,cy-25,61,50,()->toggle(f));
    }
    private void drawRow(Pen p,Feature f,int x,int cy,boolean interactive) {
        String id=f.id(),combo=prefs.shortcuts.get(id);
        boolean on=prefs.active(id),fav=prefs.favorites.contains(id);
        for(int a=0;a<2;a++) for(int b=-1;b<=1;b++)
            p.fill(oval(x+16+6*a,cy-2+b*7,3.7,3.7),interactive&&hot(id)?ON:0x98AAC1);
        p.text(f.name(),x+39,cy-(combo==null?1:13),18+2*prefs.size,on?ACCENT:INK,true,false);
        boolean edit=interactive&&hot("key"+id);
        if(combo!=null) p.label(combo,x+40,cy+14,combo.length()>15?14:16,ACCENT);
        KEYBOARD.at(p,x+219,cy,22,edit||combo!=null?ON:MUTED);
        STAR.at(p,x+261,cy,21,fav||interactive&&hot("star"+id)?GOLD:MUTED,fav);
        toggleSwitch(p,x+284,cy,on,interactive&&hot("switch"+id));
    }
    private void empty(Pen p) {
        String message=switch(filter) {
            case 4 -> "还没有收藏";
            case 5 -> "没有开启的功能";
            case HIDDEN -> "还没有隐藏的功能";
            default -> "没有可显示的功能";
        };
        p.center(query.isEmpty()?message:"没有匹配的功能",400,357,21,SUB);
        boolean hot=target("reset",330,402,140,48,()->{filter=0;query="";searching=false;});
        p.fill(round(330,402,140,48,12),alpha(ON,hot?44:19));
        p.center("查看全部",400,425,18,ACCENT);
    }
    private void scrim(Pen p) {
        controls.clear();
        target("scrim",-PAD,-PAD,CANVAS_W,CANVAS_H,this::escape);
        p.fill(round(0,0,WIDTH,HEIGHT,24),alpha(0x060B20,175));
    }
    private void box(Pen p,int x,int y,int w,int h) {
        p.fill(round(x,y,w,h,19),0xF1F7FF);
        p.line(round(x,y,w,h,19),alpha(INK,55),1.3);
        target("panel",x,y,w,h,()->{});
    }
    private void modal(Pen p) {
        scrim(p);
        box(p,267,145,526,392);
        closeButton(p,747,187);
        p.label(detail.group().label,305,190,17,ACCENT);
        p.title(detail.fullName(),305,241,26,INK);
        rule(p,305,278,450);
        boolean on=prefs.active(detail.id());
        p.label("启用",305,320,18,SUB);
        
        toggleSwitch(p,702,320,on,target("detailToggle",612,295,151,50,()->toggle(detail)));
        p.label("快捷键",305,391,18,SUB);
        shortcut(p,detail.id(),505,391,197);
        resetButton(p,detail.id(),728,391);
        rule(p,305,432,450);
        boolean fav=prefs.favorites.contains(detail.id());
        boolean hot=target("pin",427,449,206,63,()->favorite(detail));
        STAR.at(p,478,479,21,hot||fav?GOLD:SUB,fav);
        p.center(fav?"已收藏":"加入收藏",550,478,18,hot?INK:SUB);
        if(shown.stream().filter(this::hasDetails).count()>1) for(int d:new int[]{-1,1}) {
            int x=530+d*205;
            boolean active=target("arrow"+d,x-24,455,48,48,()->arrow(d));
            (d>0?NEXT:BACK).at(p,x,479,23,active?ACCENT:SUB);
        }
    }
    private boolean hasDetails(Feature feature) {
        return !feature.toggleOnly() && !forms.containsKey(feature.id());
    }

    private void selectSection(int index) {
        section=index;
        formOffset=0;
    }

    private void configPage(Pen p) {
        boolean back=target("configBack",53,163,46,44,()->formFeature=null);
        if(back) p.fill(round(53,164,42,41,11),alpha(ON,22));
        BACK.at(p,75,185,21,back?ON:SUB);
        moduleArea(formFeature,new Rectangle(100,159,638,52));
        p.title(formFeature.name(),107,185,25,INK);
        String unavailable=prefs.unavailable(formFeature.id());
        if(unavailable==null) {
            p.label("启用",625,184,18,SUB);
            toggleSwitch(p,686,185,prefs.active(formFeature.id()),
                target("configEnable",609,163,130,44,()->toggle(formFeature)));
        } else {
            p.label(unavailable,468,184,16,SUB);
        }
        List<Section> sections=forms.get(formFeature.id()).sections();
        int x=55;
        int tabWidth=sections.size()==1?128:Math.min(99,683/sections.size()-8);
        for(int i=0;i<sections.size();i++) {
            int index=i;
            boolean hot=target("section"+i,x,224,tabWidth,42,()->selectSection(index));
            if(i==section||hot) p.fill(round(x,224,tabWidth,42,13),i==section?col(ACCENT):alpha(ON,19));
            p.text(sections.get(i).title(),x+tabWidth/2,245,18,i==section?0xFFFFFF:SUB,i==section,true);
            x+=tabWidth+8;
        }
        if(formFeature.id().equals("carpet") && prefs.carpetActive) p.label("下次启动时应用",608,245,16,SUB);
        rule(p,56,279,680);
        List<Row> rows=sections.get(section).rows();
        for(int i=formOffset;i<Math.min(rows.size(),formOffset+5);i++)
            configRow(p,rows.get(i),i,312+(i-formOffset)*55);
        if(formFeature.id().equals("trident")) {
            p.label("手持激流三叉戟，按住使用键（默认右键）连续发动激流。",73,378,18,SUB);
            p.label("蓄满自动释放，松开停止连发。普通三叉戟仍由你手动投掷。",73,418,18,SUB);
        }
        if(formFeature.id().equals("beacon")) {
            p.label("主手拿信标瞄准地面中心，按鼠标中键锁定投影并开工。",73,378,18,SUB);
            p.label("满级底座需要 164 个铁块或绿宝石块，已有底座可续建。",73,418,18,SUB);
            p.label("自行走近高亮位置，切换物品停止。右键可正常放置。",73,458,18,SUB);
            p.label("完工后自动放上信标，右键信标自行选择效果。",73,498,18,SUB);
        }
        if(formFeature.id().equals("reply") && section==0 && !prefs.replyOptions().rules.isEmpty())
            p.label("捕获组示例：收到 hello Alex 时，(.+) 捕获 Alex，hi $1 就会变成 hi Alex。",73,575,16,SUB);
        if(formOffset>0) configButton(p,"formPrevious",536,559,94,"上一页",()->formOffset-=5);
        if(formOffset+5<rows.size()) configButton(p,"formNext",642,559,94,"下一页",()->formOffset+=5);
    }

    private void configRow(Pen p,Row row,int i,int y) {
        p.fill(round(56,y-24,681,48,13),alpha(0xFFFFFF,174));
        if(row instanceof Pair pair) {
            int split=pair.right() instanceof Actions?365:521;
            configCell(p,pair.left(),i,y,56,split);
            configCell(p,pair.right(),i,y,split,737);
        } else configCell(p,row,i,y,56,737);
    }

    private void configCell(Pen p,Row row,int i,int y,int left,int right) {
        boolean second=left>56;
        if(!(row instanceof Trial || row instanceof Actions))
            resets.add(new ResetArea(new Rectangle(left,y-24,right-left,48),()->resetRow(row,i,second),
                row instanceof TextList list && !list.get().get().isEmpty() ||
                row instanceof Trash trash && !trash.get().get().isEmpty()));
        if(!(row instanceof Trial)) p.label(row.label(),left+17,y,18,INK);
        String id="config"+i+(second?"b":"");
        if(row instanceof Toggle t) {
            toggleSwitch(p,674,y,t.get().getAsBoolean(),target(id,627,y-23,109,46,()->{
                t.set().accept(!t.get().getAsBoolean());
                save();
            }));
        } else if(row instanceof Key key) {
            shortcut(p,key.binding(),501,y,151);
            resetButton(p,key.binding(),698,y);
        } else if(row instanceof Numeric n) {
            if(n.slider()) {
                int x=n.sliderX();
                boolean hot=target(id+"slider",x,y-20,146,40,()->{
                    if(clickX==null) startInput(id,n,n.text());
                    else { slider=n; setSlider(clickX); }
                });
                int fill=(int)Math.round(146*(n.get().getAsInt()-n.min())/(double)(n.max()-n.min()));
                p.fill(round(x,y-3,146,6,3),alpha(ON,48));
                if(fill>0) p.fill(round(x,y-3,fill,6,3),ON);
                p.fill(oval(x-7+fill,y-7,14,14),hot?ON:ACCENT);
            }
            int extra=n.slider() || n.max()<1_000_000 ? 0 : 48;
            field(p,id,n,n.text(),n.unit(),n.fieldX()-extra,y,102+extra);
            if(n.action()!=null) {
                boolean hot=target(id+"action",620,y-18,102,36,()->{ n.action().run().run(); save(); });
                p.fill(round(620,y-18,102,36,10),hot?ON:ACCENT);
                p.center(n.action().title(),671,y,17,0xFFFFFF);
            }
        } else if(row instanceof Choice choice) {
            int x=right==737?507:175;
            String label=choice.labels().get(choice.get().getAsInt());
            if(right<737) label=p.fit(label,right-x-75,17,true);
            configButton(p,id,x,y-18,right-x-15,label,()->edit(choice));
            if(right<737) DOWN.at(p,right-34,y,16,SUB);
        } else if(row instanceof MultiChoice choice) {
            configButton(p,id,507,y-18,215,"已选 "+choice.get().get().size()+"/"+choice.labels().size(),()->edit(choice));
        } else if(row instanceof Trash trash) {
            int count=trash.get().get().size();
            configButton(p,id,507,y-18,215,count==0?"选择物品":"已选 "+count+" 项",()->edit(trash));
        } else if(row instanceof TextList list) {
            var items=list.get().get();
            int x=right==737?507:175;
            String label=items.size()+" 项";
            if(right<737) label=items.isEmpty()?"添加回复":items.size()==1?items.getFirst():label+" · "+items.getFirst();
            configButton(p,id,x,y-18,right-x-15,label,()->edit(list));
        } else if(row instanceof Text text) {
            String value=text.get().get();
            field(p,id,text,value,"",175,y,547);
        } else if(row instanceof Actions actions) {
            int step=second?90:108;
            int x=(second?728:722)-actions.buttons().size()*step;
            for(var action:actions.buttons()) {
                configButton(p,id+"_"+x,x,y-18,step-6,action.title(),()->{action.run().run();save();});
                x+=step;
            }
        } else if(row instanceof Trial trial) {
            configButton(p,id,left+12,y-18,right-left-27,"预览回复",()->edit(trial));
        }
    }

    private void startInput(String id, Row row, String value) {
        editingId="input"+id;
        editor=row;
        line.reset(value,row instanceof Numeric);
        editError="";
        focus="";
    }
    void field(Pen p,String id,Row row,String value,String unit,int x,int y,int w) {
        String inputId="input"+id;
        boolean editing=inline() && editingId.equals(inputId);
        boolean hot=target(inputId,x,y-19,w,38,()->{
            if(!editing) startInput(id,row,value);
            inputX=x+10;
            if(clickX!=null && (editing || row instanceof Text)) point(clickX,shiftClick && editing);
            if(doubleClick) line.selectAll();
            selecting=clickX!=null;
        });
        p.fill(round(x,y-18,w,36,10),editing?col(0xFFFFFF):alpha(ON,hot?36:18));
        if(editing) {
            p.line(round(x,y-18,w,36,10),editError.isEmpty()?ON:0xBD3652,1.5);
            int reserved=unit.isEmpty()?0:24;
            if(!editError.isEmpty() && row instanceof Text) {
                reserved=p.width(editError,15,false)+15;
                p.label(editError,x+w-reserved,y,15,0xAB334F);
            }
            input(p,x+10,y,w-20-reserved,"");
            if(!unit.isEmpty()) p.label(unit,x+w-27,y,16,SUB);
            if(!editError.isEmpty() && row instanceof Numeric) p.label(p.fit(editError,236,15,false),95,y+17,15,0xAB334F);
        } else {
            String label=value.isBlank()?"点击填写":value+(unit.isEmpty()?"":" "+unit);
            p.center(p.fit(label,w-14,17,true),x+w/2,y,17,value.isBlank()?MUTED:hot?ON:INK);
        }
    }
    private void setSlider(int x) {
        double ratio=Math.clamp((x-slider.sliderX())/146.0,0,1);
        slider.set().accept(slider.min()+(int)Math.round(ratio*(slider.max()-slider.min())));
        dirty=true;
    }

    void configButton(Pen p,String id,int x,int y,int width,String label,Runnable action) {
        boolean hot=target(id,x,y,width,36,action);
        p.fill(round(x,y,width,36,10),hot?alpha(ON,40):alpha(ON,18));
        Shape clip=p.g.getClip();
        p.g.clipRect(x+7,y,width-14,36);
        label=p.fit(label,width-16,17,true);
        p.center(label,x+width/2,y+18,17,hot?ON:INK);
        p.g.setClip(clip);
    }

    private void edit(Row row) {
        editor=row;
        if(row instanceof Trash) trashPanel.reset();
        line.reset(row instanceof Trial trial?trial.sample().get():"",row instanceof Trial);
        editError="";
        listIndex=-1;
        listOffset=row instanceof Choice choice?Math.clamp(choice.get().getAsInt()-2,0,Math.max(0,choice.labels().size()-5)):0;
        wheel=0;
    }

    private void configEditor(Pen p) {
        scrim(p);
        if(editor instanceof Trash trash) {
            int height=trashPanel.height();
            box(p,228,83,604,height);
            trashPanel.paint(this,p,trash,this::save,()->editor=null);
            return;
        }
        box(p,266,151,528,380);
        p.title(editor.label(),299,195,25,INK);
        boolean hot=target("editClose",729,170,46,46,()->editor=null);
        X.at(p,752,193,22,hot?ON:INK);
        rule(p,299,226,453);
        if(editor instanceof TextList list) listEditor(p,list);
        else if(editor instanceof Trial trial) {
            p.label("仅预览，不会发送",422,196,16,SUB);
            editInput(p,301,246,450,"输入测试内容");
            String draft=line.text();
            List<String> lines=draft.isEmpty()?List.of():trial.preview().apply(draft);
            if(!draft.isEmpty()) p.label(lines.isEmpty()?"无匹配回复":"回复内容",306,313,16,SUB);
            for(int i=listOffset;i<Math.min(lines.size(),listOffset+4);i++)
                p.label(p.fit(lines.get(i),437,18,false),306,347+35*(i-listOffset),18,INK);
            listPaging(p,lines.size(),4);
        } else if(editor instanceof Choice choice) {
            optionRows(p,choice.labels(),Set.of(choice.get().getAsInt()),index->{
                choice.set().accept(index);
                editor=null;
                save();
            });
        } else if(editor instanceof MultiChoice choice) {
            p.label("已选 "+choice.get().get().size()+"/"+choice.labels().size(),303,490,17,SUB);
            configButton(p,"all",524,471,99,"全选",()->{
                Set<Integer> all=new LinkedHashSet<>();
                for(int i=0;i<choice.labels().size();i++) all.add(i);
                choice.set().accept(all);
                save();
            });
            configButton(p,"none",634,471,117,"取消全选",()->{choice.set().accept(Set.of());save();});
            optionRows(p,choice.labels(),choice.get().get(),index->{
                var selected=new LinkedHashSet<>(choice.get().get());
                if(!selected.remove(index)) selected.add(index);
                choice.set().accept(Set.copyOf(selected));
                save();
            });
        }
    }

    private void editInput(Pen p,int x,int y,int w,String placeholder) {
        target("configInput",x,y,w,38,()->{
            if(clickX!=null) point(clickX,shiftClick);
            if(doubleClick) line.selectAll();
            selecting=true;
        });
        p.fill(round(x,y,w,38,10),0xFFFFFF);
        p.line(round(x,y,w,38,10),alpha(ON,132),1.4);
        input(p,x+12,y+19,w-24,placeholder);
    }

    private double wheel;
    public boolean scroll(int x,int y,double amount) {
        if(moduleListOpen() && (!holding() || dragging) && x>=40 && x<769 && y>=211 && y<601) {
            if(maxRow==0) return false;
            moduleWheel+=amount;
            int step=(int)moduleWheel;
            moduleWheel-=step;
            setFirstRow(firstRow-step);
            return true;
        }
        if(context!=null || holding() || choosing || recording()) return true;
        if(page==2) {
            if(inline()) { commitEditor();dirty=true;if(inline()) return true; }
            plugins.scroll(x,y,amount);dirty=true;return true;
        }
        if(editor instanceof Trash) {
            wheel+=amount;
            int step=(int)wheel;
            wheel-=step;
            trashPanel.scroll(-step);
            dirty=true;
            return true;
        }
        if(editor instanceof MultiChoice || editor instanceof Choice) {
            int size=editor instanceof MultiChoice c?c.labels().size():((Choice)editor).labels().size();
            wheel+=amount;
            int step=(int)wheel;
            wheel-=step;
            listOffset=Math.clamp(listOffset-step,0,Math.max(0,size-5));
            dirty=true;
            return true;
        }
        if(modalEditor()) return false;
        List<Row> rows;
        int start,gap;
        if(formFeature!=null) {
            rows=forms.get(formFeature.id()).sections().get(section).rows();
            start=312; gap=55;
        } else if(page==1 && settingsTab==0) {
            rows=general(prefs);
            start=272; gap=68;
        } else return false;
        int i=(int)Math.round((y-start)/(double)gap);
        int index=i+(formFeature==null?0:formOffset);
        if(i<0 || i>=5 || index>=rows.size() || Math.abs(y-start-i*gap)>24
           || !(rows.get(index) instanceof Numeric n)
           || x<Math.min(371,n.sliderX()) || x>(n.action()==null?736:n.fieldX()+102)) return false;
        if(inline()) { commitEditor(); dirty=true; if(inline()) return true; }
        wheel+=amount;
        int step=(int)wheel;
        wheel-=step;
        if(step==0) return true;
        int jump=n.unit().equals("秒") && n.perUnit()==1000?50:
            n.unit().equals("格") && n.max()==2048?16:1;
        n.set().accept(Math.clamp(n.get().getAsInt()+step*jump,n.min(),n.max()));
        save();
        dirty=true;
        return true;
    }

    private void optionRows(Pen p,List<String> labels,Set<Integer> selected,java.util.function.IntConsumer choose) {
        int limit=Math.min(labels.size(),listOffset+5);
        for(int i=listOffset;i<limit;i++) {
            int index=i,y=241+(i-listOffset)*43;
            boolean hot=target("option"+i,300,y,451,38,()->choose.accept(index));
            boolean on=selected.contains(i);
            p.fill(round(300,y,451,38,10),alpha(ON,on?43:hot?26:12));
            p.label(p.fit(labels.get(i),390,18,false),316,y+19,18,on?ON:INK);
            if(on) CHECK.at(p,727,y+19,19,ON);
        }
        if(labels.size()>5) {
            int thumb=210*5/labels.size();
            int y=241+(210-thumb)*listOffset/(labels.size()-5);
            p.fill(round(761,241,5,210,3),alpha(INK,20));
            p.fill(round(761,y,5,thumb,3),alpha(ON,151));
        }
    }

    private void listEditor(Pen p,TextList list) {
        List<String> items=list.get().get();
        int limit=Math.min(items.size(),listOffset+4);
        for(int i=listOffset;i<limit;i++) {
            int index=i,y=239+(i-listOffset)*44;
            String value=items.get(i);
            configButton(p,"item"+i,299,y,326,value,()->{listIndex=index;line.reset(value,false);editError="";});
            if(i>0) configButton(p,"up"+i,631,y,50,"↑",()->{
                var changed=new ArrayList<>(list.get().get());
                Collections.swap(changed,index,index-1);
                list.set().accept(List.copyOf(changed));
                listIndex=-1;
                line.reset("",false);
                save();
            });
            configButton(p,"delete"+i,688,y,63,"删除",()->{
                var changed=new ArrayList<>(list.get().get());
                changed.remove(index);
                list.set().accept(List.copyOf(changed));
                if(listOffset>=changed.size()) listOffset=Math.max(0,listOffset-4);
                listIndex=-1;
                line.reset("",false);
                save();
            });
        }
        editInput(p,299,420,342,"新增条目");
        if(!editError.isEmpty()) p.label(editError,526,490,15,0xAB334F);
        configButton(p,"editSave",650,420,101,listIndex<0?"添加":"保存",this::commitEditor);
        listPaging(p,items.size(),4);
    }

    private void listPaging(Pen p,int size,int count) {
        if(listOffset>0) configButton(p,"previous",299,475,95,"上一页",()->listOffset-=count);
        if(listOffset+count<size) configButton(p,"next",405,475,95,"下一页",()->listOffset+=count);
    }

    private void commitEditor() {
        String draft=line.text();
        if(editor instanceof Numeric number) {
            if(draft.isBlank()) { editor=null; return; }
            try { number.set().accept(number.parse(draft)); }
            catch(IllegalArgumentException e) { editError="请输入数字"; return; }
            editor=null;
            if(page!=2) save();
        } else if(editor instanceof TextList list && !draft.isBlank()) {
            String error=list.validate().apply(draft.strip());
            if(error!=null) { editError=error; return; }
            var changed=new ArrayList<>(list.get().get());
            if(listIndex<0) changed.add(draft.strip());
            else changed.set(listIndex,draft.strip());
            list.set().accept(List.copyOf(changed));
            listOffset=Math.min(((listIndex<0?changed.size()-1:listIndex)/4)*4,Math.max(0,(list.get().get().size()-1)/4*4));
            listIndex=-1;
            line.reset("",false);
            save();
        } else if(editor instanceof Text text) {
            if(draft.isBlank()) { editor=null; return; }
            String value=draft.strip();
            String error=text.validate().apply(value);
            if(error!=null && !error.isEmpty()) { editError=error; return; }
            text.set().accept(value);
            editor=null;
            save();
        }
    }
    private void recorder(Pen p) {
        scrim(p);
        box(p,258,210,544,262);
        p.center(name(recording),530,256,23,INK);
        p.fill(round(302,294,456,71,12),alpha(ACCENT,23));
        p.center(warning.isEmpty()?(chordPreview.isEmpty()?"按下按键，松开确认":chordPreview):warning,530,329,warning.isEmpty()?21:16,ACCENT);

        boolean reset=target("resetKey",348,391,160,46,()->capture("reset"));
        p.center("清除绑定",428,414,18,reset?ACCENT:INK);
        boolean cancel=target("cancel",552,391,160,46,this::escape);
        p.center("取消",632,414,18,cancel?ACCENT:INK);
    }
    private void resetButton(Pen p,String id,int x,int y) {
        boolean active=target("reset"+id,x-24,y-20,48,40,()->{prefs.shortcuts.remove(id);save();});
        p.text("重置",x,y,17,active?ACCENT:prefs.shortcuts.containsKey(id)?INK:MUTED,false,true);
    }
    private boolean copyExpired() {
        return !copiedLink.isEmpty() && System.nanoTime()>=copiedUntil;
    }
    private void linkButton(Pen p,String label,String url,int x) {
        boolean hot=target(label,x,169,132,42,()->{
            clipboard.accept(url);
            copiedLink=label;
            copiedUntil=System.nanoTime()+1_600_000_000L;
        });
        boolean copied=copiedLink.equals(label);
        p.fill(round(x,169,132,42,13),alpha(ON,hot?36:18));
        (copied?CHECK:COPY).at(p,x+25,190,18,ACCENT);
        p.center(copied?"已复制":label,x+79,190,18,hot||copied?ACCENT:INK);
    }
    private void settings(Pen p) {
        for(int i=0;i<2;i++) {
            int tab=i,x=55+120*i;
            boolean hot=target("settings"+i,x,169,111,42,()->settingsTab=tab);
            if(settingsTab==i||hot) p.fill(round(x,169,111,42,13),settingsTab==i?col(ACCENT):alpha(ON,19));
            p.text(i==0?"常规":"版本更新",x+55,190,18,settingsTab==i?0xFFFFFF:SUB,settingsTab==i,true);
        }
        if(status.phase()==AVAILABLE || status.phase()==STAGED) p.fill(oval(270,172,8,8),GOLD);
        linkButton(p,"GitHub",PROJECT_URL,461);
        linkButton(p,"报告 BUG",PROJECT_URL+"/issues/new",605);
        rule(p,56,228,680);
        if(settingsTab==1) { updatePage(p); return; }
        var rows=general(prefs);
        for(int i=0;i<rows.size();i++) configRow(p,rows.get(i),i,272+i*68);
    }
    private void updatePage(Pen p) {
        Art.pie(p,75,260,80);
        p.title("MomoHub  v"+BUILD.version(),175,283,25,INK);
        p.label(p.fit(status.message(),345,18,false),177,324,18,status.phase()==FAILED?0xAB334F:status.phase()==STAGED?ON:SUB);
        boolean busy=status.locked();
        boolean active=!busy&&target("update",530,270,180,60,()->updates.start(Mirror.of(prefs.mirror),false));
        p.fill(round(530,270,180,60,13),busy?MUTED:active?ON:ACCENT);
        (status.phase()==STAGED?CHECK:status.phase()==AVAILABLE?CLOUD:RELOAD).at(p,565,300,21,BASE);
        p.center(status.action(),637,299,19,BASE);
        if(status.phase()==DOWNLOADING) p.fill(round(530,345,1.8*status.progress(),5,3),ON);
        rule(p,73,367,646);
        boolean auto=target("automatic",65,376,664,84,()->{
            prefs.automatic=!prefs.automatic;
            save();
            updates.automatic(prefs.automatic,Mirror.of(prefs.mirror));
        });
        resets.add(new ResetArea(new Rectangle(65,376,664,84),()->{
            if(!prefs.automatic) {
                prefs.automatic=true;
                updates.automatic(true,Mirror.of(prefs.mirror));
            }
        },false));
        resets.add(new ResetArea(new Rectangle(65,474,664,96),()->prefs.mirror=0,false));
        RELOAD.at(p,104,418,26,ACCENT);
        p.title("自动更新",145,417,20,INK);
        toggleSwitch(p,661,418,prefs.automatic,auto);
        rule(p,73,466,646);
        GLOBE.at(p,104,521,26,ACCENT);
        p.title("下载线路",145,520,20,INK);
        boolean pick=target("mirrors",468,494,243,54,()->choosing=true);
        p.fill(round(468,494,243,54,11),pick?alpha(ON,22):alpha(0xFFFFFF,206));
        p.label(Mirror.of(prefs.mirror).label,491,520,18,INK);
        DOWN.at(p,684,521,19,SUB);
    }
    private void mirrorMenu(Pen p) {
        scrim(p);
        int top=195, rowHeight=45;
        box(p,458,top-10,263,Mirror.values().length*rowHeight+20);
        for(Mirror m:Mirror.values()) {
            int y=top+rowHeight*m.ordinal();
            boolean selected=Mirror.of(prefs.mirror)==m;
            boolean hot=target("mirror"+m.ordinal(),468,y,243,rowHeight,()->{prefs.mirror=m.ordinal();save();choosing=false;});
            if(hot) p.fill(round(468,y,243,rowHeight,10),alpha(ON,25));
            p.label(m.label,489,y+22,18,selected?ACCENT:INK);
            if(selected) CHECK.at(p,684,y+22,20,ACCENT);
        }
    }
}
