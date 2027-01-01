package dev.momohub.store.runtime;

import static dev.momohub.Texts.t;

import dev.momohub.platform.ScreenCompat;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import dev.momohub.ui.HubScreen;
import dev.momohub.ui.LineEdit;
import dev.momohub.ui.StorePanel;
import dev.momohub.ui.StorePanel.Tile;
import dev.momohub.store.StoreSearch;
import dev.momohub.store.StoreAmount;
import java.awt.image.BufferedImage;
import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.*;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.*;
import static com.mojang.blaze3d.platform.InputConstants.*;
import static dev.momohub.ui.StorePanel.*;

final class StoreScreen extends Screen {
    private static final Identifier ID=Identifier.fromNamespaceAndPath("momohub","barrel_stock");
    private final StoreClient store;
    private final int percent;
    private Map<Stock,Integer> stock,loose;
    private final Map<Stock,Integer> bag=new HashMap<>();
    private final Map<Stock,Integer> batch=new LinkedHashMap<>();
    private String limit="";
    private final Catalog catalog;
    private final Map<Item,Integer> types;
    private final LineEdit query=new LineEdit(),amount=new LineEdit();
    private final List<Entry> visible=new ArrayList<>();
    private record Entry(Stock key,Tile tile,String search,int category,boolean emptyBox) {}
    private List<Entry> entries=List.of();
    private StoreIndex inventory;
    static final class Catalog {
        private final Map<Item,Integer> types=new IdentityHashMap<>();
        private StoreIndex source;
        private long revision=-1;
        private net.minecraft.locale.Language language;
        private List<Entry> boxed=List.of(),flat=List.of();
    }
    private StoreAmount amounts=StoreAmount.NONE;
    private Entry selected;
    private int offset,category,focus,maximum,hover=-1;
    private boolean deposit,dirty=true,dragging;
    private float scale,left,top;
    private BufferedImage canvas,background;
    private DynamicTexture texture;
    private net.minecraft.locale.Language renderedLanguage;
    private Entry preview;
    private List<ItemStack> previewSlots=List.of();
    private int previewX,previewY;
    private String status="";
    private net.minecraft.client.gui.components.IMEPreeditOverlay preedit; // modern-ime

    StoreScreen(StoreClient store,int percent) {
        super(Component.translatable("momohub.feature.store"));
        this.store=store;
        catalog=store.catalog;
        types=catalog.types;
        this.percent=percent;
    }
    @Override protected void init() {
        scale=(float)Math.min(width/1100.0,height/722.0)*percent/100;
        left=(width-1060*scale)/2; top=(height-682*scale)/2;
        if(types.isEmpty()) {
            CreativeModeTabs.tryRebuildTabContents(minecraft.level.enabledFeatures(),false,minecraft.level.registryAccess());
            for(var tab:CreativeModeTabs.allTabs()) {
                var id=BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
                if(id==null) continue;
                int group=switch(id.getPath()) {
                    case "building_blocks","natural_blocks" -> 1;
                    case "colored_blocks","functional_blocks" -> 2;
                    case "redstone_blocks" -> 3;
                    case "combat" -> 4;
                    case "tools_and_utilities" -> 5;
                    case "food_and_drinks" -> 6;
                    case "ingredients" -> 7;
                    default -> 8;
                };
                if(group<8) for(var s:tab.getDisplayItems()) types.merge(s.getItem(),group,Math::max);
            }
        }
        refresh();
    }
    private void add(Map<Stock,Integer> map,ItemStack stack) {
        if(!stack.isEmpty()) map.merge(new Stock(stack),stack.getCount(),Integer::sum);
    }
    void refresh() {
        inventory=store.index();
        loose=inventory.loose;
        bag.clear(); batch.clear();
        preview=null;
        if(deposit) selected=null;
        for(int i=0;i<36;i++) add(bag,minecraft.player.getInventory().getItem(i));
        var language=net.minecraft.locale.Language.getInstance();
        boolean reuse=catalog.source==inventory && catalog.language==language;
        if(!reuse || catalog.revision!=inventory.revision) {
            var existing=new HashMap<Stock,Entry>();
            if(reuse) {
                for(var e:catalog.flat) existing.put(e.key,e);
                for(var e:catalog.boxed) existing.put(e.key,e);
            }
            var keywords=new HashMap<Stock,String>();
            catalog.boxed=build(loose,keywords,existing);
            catalog.flat=build(inventory.flat,keywords,existing);
            catalog.source=inventory;
            catalog.language=language;
            catalog.revision=inventory.revision;
        }
        switchView();
    }
    private void switchView() {
        preview=null;
        stock=deposit || store.showBoxes()?loose:inventory.flat;
        entries=deposit?build(bag,new HashMap<>(),Map.of()):store.showBoxes()?catalog.boxed:catalog.flat;
        filter();
    }
    private String search(Stock key) {
        var stack=key.sample();
        return StoreSearch.index(stack.getHoverName().getString())+" "+BuiltInRegistries.ITEM.getKey(stack.getItem());
    }
    private List<Entry> build(Map<Stock,Integer> counts,Map<Stock,String> keywords,Map<Stock,Entry> existing) {
        return counts.entrySet().stream().map(e->{
            var prior=existing.get(e.getKey());
            if(prior!=null && prior.tile.count()==e.getValue()) return prior;
            var stack=e.getKey().sample();
            String name=stack.getHoverName().getString();
            int max=stack.isDamageableItem()?stack.getMaxDamage():0;
            var tile=new Tile(name,e.getValue(),max-stack.getDamageValue(),max);
            var inside=inventory.inside(e.getKey());
            if(counts==bag && Stock.box(stack) && inside.isEmpty()) {
                inside=new HashSet<>();
                for(var item:Stock.contents(stack)) inside.add(new Stock(item));
            }
            var index=new StringBuilder(keywords.computeIfAbsent(e.getKey(),this::search));
            int groups=1<<types.getOrDefault(stack.getItem(),8);
            for(var item:inside) {
                index.append(' ').append(keywords.computeIfAbsent(item,this::search));
                groups|=1<<types.getOrDefault(item.sample().getItem(),8);
            }
            return new Entry(e.getKey(),tile,index.toString(),groups,Stock.box(stack) && inside.isEmpty());
        }).sorted(Comparator.comparing(Entry::emptyBox).reversed()
            .thenComparingInt(e->-e.tile.count()).thenComparing(e->e.tile.name())).toList();
    }
    private void filter() {
        String q=query.text().strip().toLowerCase(Locale.ROOT);
        visible.clear();
        if(category==0 && q.isEmpty()) visible.addAll(entries);
        else for(var e:entries) if((category==0 || (e.category&(1<<category))!=0) && e.search.contains(q)) visible.add(e);
        offset=Math.clamp(offset,0,extra());
        Entry prior=selected;
        select(deposit && !batch.isEmpty()?prior:prior==null?null:visible.stream().filter(e->e.key.equals(prior.key)).findFirst().orElse(null));
    }
    private void select(Entry e) {
        selected=e;
        maximum=0;
        amounts=StoreAmount.NONE;
        limit="";
        if(e!=null) {
            var inv=minecraft.player.getInventory();
            int room=deposit?inventory.capacity(e.key):e.key.player(inv,true);
            maximum=Math.min(e.tile.count(),room);
            int scattered=loose.getOrDefault(e.key,0);
            int boxes=0;
            if(!deposit && !store.showBoxes() && e.tile.count()>scattered) {
                int packed=e.tile.count()-scattered;
                boxes=Math.min(Stock.freeSlots(inv),inventory.full.getOrDefault(e.key,0));
            limit=boxes>0?t("store.full_boxes","满盒 %s · 散货 %s",inventory.full.get(e.key),scattered):
                store.quick()?t("store.box_contents","盒内 %s · 散货 %s",packed,scattered):t("ui.enable_quick_shulker_access","启用快捷潜影盒取盒内物品");
                if(!store.quick()) maximum=Math.min(maximum,scattered);
                else if(maximum>scattered) {
                    int capacity=Math.max(scattered,room-e.key.sample().getMaxStackSize());
                    if(minecraft.player.getInventory().getFreeSlot()<0) capacity=scattered;
                    maximum=Math.min(maximum,capacity);
                    if(maximum<=scattered && boxes==0) limit=t("ui.leave_a_free_inventory_slot","拆盒需预留背包空位");
                }
                if(room==0) limit=t("ui.inventory_full","背包已满");
            }
            amounts=new StoreAmount(maximum,e.key.perBox(),boxes,room,scattered,e.tile.count());
            maximum=amounts.maximum();
        }
        quantity(e==null?0:batch.getOrDefault(e.key,amounts.singles()==0?amounts.perBox():
            Math.min(amounts.singles(),e.key.sample().getMaxStackSize())));
    }
    private void quantity(int n) {
        amount.reset(String.valueOf(maximum==0?0:Math.clamp(n,1,maximum)),false);
        if(deposit && selected!=null && batch.containsKey(selected.key)) batch.put(selected.key,number());
        dirty=true;
    }
    private int number() {
        try { return Integer.parseInt(amount.text()); }
        catch(NumberFormatException invalid) { return 0; }
    }
    private int extra() { return Math.max(0,(visible.size()+COLS-1)/COLS-ROWS); }
    private int x(double x) { return (int)Math.floor((x-left)/scale); }
    private int y(double y) { return (int)Math.floor((y-top)/scale); }
    private Entry at(int i) {
        int index=offset*COLS+i;
        return i>=0 && i<ROWS*COLS && index<visible.size()?visible.get(index):null;
    }
    private boolean paintedBusy;
    private void paint() {
        List<Tile> tiles=new ArrayList<>();
        int index=-1,marked=0;
        for(int i=0;at(i)!=null;i++) {
            if(at(i)==selected) index=i;
            if(batch.containsKey(at(i).key)) marked|=1<<i;
            tiles.add(at(i).tile);
        }
        var state=new StorePanel.State(deposit,category,offset,visible.size(),inventory.size,index,tiles,
            selected==null?null:selected.tile,selected==null?0:stock.getOrDefault(selected.key,0),
            selected==null?0:bag.getOrDefault(selected.key,0),amounts,number(),focus,status,store.busy(),
            store.showBoxes(),marked,batch.size(),limit);
        if(!dirty && paintedBusy && state.busy()) {
            HubScreen.upload(canvas,texture,StorePanel.paintFooter(canvas,background,state));
        } else {
            StorePanel.paint(canvas,background,state,query,amount);
            HubScreen.upload(canvas,texture);
        }
        paintedBusy=state.busy();
        dirty=false;
    }
    private void icon(GuiGraphicsExtractor g,Entry entry,int x,int y,float size) {
        g.pose().pushMatrix();
        g.pose().translate(x,y).scale(size/16);
        g.item(entry.key.sample(),0,0);
        g.pose().popMatrix();
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float tick) {
        var language=net.minecraft.locale.Language.getInstance();
        if(renderedLanguage!=language) {
            renderedLanguage=language;
            if(catalog.language!=language) refresh();
            if(canvas!=null) background=StorePanel.background(canvas.getWidth(),canvas.getHeight());
            dirty=true;
        }
        g.fill(0,0,width,height,0x8D152237);
        int x=x(mx),y=y(my);
        int tile=tile(x,y);
        String now=store.status();
        boolean progress=!now.equals(status) || paintedBusy!=store.busy();
        status=now;
        hover=tile;
        if(canvas==null) {
            double density=Math.clamp(minecraft.getWindow().getWidth()/1100.0,1,2);
            int w=(int)(1060*density),h=(int)(682*density);
            canvas=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
            background=StorePanel.background(w,h);
            texture=HubScreen.createTexture("MomoHub barrels",w,h);
            minecraft.getTextureManager().register(ID,texture);
            dirty=true;
        }
        if(dirty || progress) paint();
        g.pose().pushMatrix();
        g.pose().translate(left,top).scale(scale);
        var sampler=RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        g.blit(texture.getTextureView(),sampler,0,0,1060,682,0f,1f,0f,1f);
        if(at(hover)!=null) {
            int tx=X+hover%COLS*CW,ty=Y+hover/COLS*CH;
            g.fill(tx+7,ty+6,tx+CW-7,ty+CH-7,0x20459AFF);
        }
        for(int i=0;at(i)!=null;i++) icon(g,at(i),X+i%COLS*CW+11,Y+i/COLS*CH+14,40);
        if(selected!=null) icon(g,selected,876,222,70);
        int cx=focus==1?531+caret(query,162):866+caret(amount,90),cy=focus==1?58:496;
        if(focus>0 && edit().visible()) g.fill(cx,cy-12,cx+2,cy+11,0xFF2167BC);
        g.pose().popMatrix();
        Entry tooltip=x>=866 && x<956 && y>=212 && y<302?selected:at(hover);
        if(!preview(g,tooltip,mx,my,x,y) && tooltip!=null) {
            g.requestCursor(CursorTypes.POINTING_HAND);
            g.setTooltipForNextFrame(font,tooltip.key.sample(),mx,my);
        }
        if(focus==1 && preedit!=null) { // modern-ime
            preedit.updateInputPosition((int)(left+cx*scale),(int)(top+cy*scale)); // modern-ime
            g.setPreeditOverlay(preedit); // modern-ime
        } // modern-ime
    }
    private boolean preview(GuiGraphicsExtractor g,Entry entry,int mx,int my,int x,int y) {
        var client=minecraft;
        boolean alt=isKeyDown(client.getWindow(),KEY_LALT) || isKeyDown(client.getWindow(),KEY_RALT);
        if(!alt || preview==null) {
            if(entry==null || !Stock.box(entry.key.sample())) { preview=null; return false; }
            if(preview!=entry) previewSlots=Stock.slots(entry.key.sample());
            preview=entry;
            int col=hover>=0?X+hover%COLS*CW:866;
            previewX=Math.clamp(col+CW+396<=1060?col+CW+8:col-396,4,668);
            previewY=Math.clamp(hover>=0?Y+hover/COLS*CH:212,4,498);
        }
        g.nextStratum();
        g.pose().pushMatrix();
        g.pose().translate(left+previewX*scale,top+previewY*scale).scale(scale*2);
        g.fill(2,0,192,90,0xF51C3552);
        g.fill(0,2,2,88,0xF51C3552);
        g.fill(192,2,194,88,0xF51C3552);
        g.text(font,font.plainSubstrByWidth(preview.tile.name(),146),8,6,0xFFF0F7FF,false);
        g.text(font,alt?"ALT •":"ALT",165,6,alt?0xFF98E4FF:0xFFABC6E3,false);
        int hoverSlot=-1;
        for(int i=0;i<27;i++) {
            int px=7+i%9*20,py=20+i/9*21;
            int dx=x-previewX-2*px,dy=y-previewY-2*py;
            boolean over=alt && dx>=0 && dy>=0 && dx<40 && dy<42;
            g.fill(px,py,px+19,py+20,over?0xFF83B6E8:0xFF425E7C);
            var item=previewSlots.get(i);
            if(item.isEmpty()) continue;
            g.item(item,px+1,py+2);
            g.itemDecorations(font,item,px+1,py+2);
            if(over) hoverSlot=i;
        }
        g.pose().popMatrix();
        if(hoverSlot>=0) g.setTooltipForNextFrame(font,previewSlots.get(hoverSlot),mx,my);
        return true;
    }
    private void focus(int next) {
        if(focus==2 && next!=2 && (deposit || amounts.allowed(number()))) quantity(number());
        if(focus!=next) {
            minecraft.onTextInputFocusChange(this,next==1); // modern-ime
            preedit=null; // modern-ime
        }
        focus=next; dirty=true;
    }
    private LineEdit edit() { return focus==1?query:amount; }
    private void input(String value) {
        if(focus==1) query.insert(value,60);
        else if(value.matches("[0-9]+")) amount.insert(value,9);
        changed();
    }
    private void changed() {
        dirty=true;
        if(focus==1) { offset=0; filter(); }
    }
    private void submit() {
        if(store.busy()) { store.cancel(); return; }
        if(deposit && !batch.isEmpty()) store.submitBatch(batch);
        else if(selected!=null && amounts.allowed(number())) store.submit(selected.key,deposit,number());
        dirty=true;
    }
    private void thumb(int y) {
        int h=Math.max(30,424*ROWS/(extra()+ROWS));
        offset=Math.clamp((int)Math.round((y-Y-5-h/2.0)*extra()/(424-h)),0,extra());
        dirty=true;
    }
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean twice) {
        int x=x(e.x()),y=y(e.y());
        if(preview!=null && e.hasAltDown() && x>=previewX && x<previewX+388 && y>=previewY && y<previewY+180) return true;
        if(e.button()!=MOUSE_BUTTON_LEFT) return true;
        if(x>=996 && x<1046 && y>=18 && y<66) { onClose(); return true; }
        if(store.busy()) {
            if(x>=798 && x<1024 && y>=590 && y<646) submit();
            return true;
        }
        if(y>=34 && y<82 && x>=484 && x<735) {
            focus(1);
            if(x>695) { query.reset("",false); changed(); }
            else query.point(x-531,e.hasShiftDown(),StorePanel::textWidth);
            return true;
        }
        if(selected!=null && x>=851 && x<971 && y>=473 && y<520) {
            focus(2); amount.selectAll(); return true;
        }
        focus(0);
        if(y>=614 && y<660 && x>=572 && x<740) {
            if(!deposit) { store.toggleBoxes(); selected=null; offset=0; switchView(); }
            else if(x>=666) { batch.clear(); select(null); }
        } else if(x>=301 && x<467 && y>=34 && y<82) {
            deposit=x>=384; category=offset=0; selected=null; query.reset("",false); refresh();
        } else if(x>=34 && x<736 && y>=108 && y<147) {
            category=(x-34)/78; offset=0; filter();
        } else if(x>=737 && x<757 && y>=Y && y<610 && extra()>0) {
            dragging=true; thumb(y);
        } else if(at(tile(x,y))!=null) {
            var entry=at(tile(x,y));
            if(deposit && batch.remove(entry.key)!=null) {
                select(entries.stream().filter(v->batch.containsKey(v.key)).findFirst().orElse(null));
            } else {
                select(entry);
                if(deposit && maximum>0) batch.put(entry.key,number());
            }
        } else if(x>=798 && x<1024 && y>=590 && y<646) submit();
        else if(selected!=null && x>=798 && x<1024) {
            if(y>=473 && y<520) quantity(amounts.step(number(),x<911?-1:1));
            if(y>=531 && y<572) {
                if(amounts.boxes()>0 && x>=875 && x<949) quantity(amounts.perBox());
                else if(x>=911) quantity(maximum);
                else if(amounts.singles()>0) quantity(Math.min(amounts.singles(),selected.key.sample().getMaxStackSize()));
            }
        }
        return true;
    }
    @Override public boolean mouseDragged(MouseButtonEvent e,double dx,double dy) {
        if(dragging && extra()>0) thumb(y(e.y()));
        return true;
    }
    @Override public boolean mouseReleased(MouseButtonEvent e) { dragging=false; return true; }
    @Override public boolean mouseScrolled(double mx,double my,double h,double v) {
        if(v==0 || store.busy()) return true;
        int step=v>0?1:-1;
        if(x(mx)>=798 && y(my)>452 && selected!=null) quantity(amounts.step(number(),step));
        else offset=Math.clamp(offset-step,0,extra());
        dirty=true; return true;
    }
    @Override public boolean preeditUpdated(PreeditEvent e) { // modern-ime
        preedit=e==null || e.fullText().isEmpty()?null:new net.minecraft.client.gui.components.IMEPreeditOverlay(e,font,width-16); // modern-ime
        return focus==1; // modern-ime
    } // modern-ime
    @Override public boolean charTyped(CharacterEvent e) {
        if(focus==0 || !e.isAllowedChatCharacter()) return false;
        input(e.codepointAsString());
        preedit=null; // modern-ime
        return true;
    }
    @Override public boolean keyPressed(KeyEvent e) {
        int k=e.key();
        boolean ctrl=e.hasControlDown(),shift=e.hasShiftDown();
        if(k==KEY_ESCAPE) { if(focus!=0) focus(0); else onClose(); return true; }
        if(store.busy()) return true;
        if(ctrl && k==KEY_F) { focus(1); query.selectAll(); return true; }
        if(k==KEY_RETURN || k==KEY_NUMPADENTER) {
            if(focus!=0) focus(0);
            else submit();
            return true;
        }
        if(focus==0) return super.keyPressed(e);
        var line=edit();
        if(ctrl && k==KEY_A) line.selectAll();
        else if(ctrl && k==KEY_V) input(minecraft.keyboardHandler.getClipboard());
        else if(ctrl && (k==KEY_X || k==KEY_C)) {
            minecraft.keyboardHandler.setClipboard(line.selected());
            if(k==KEY_X) line.insert("",60);
        } else if(k==KEY_BACKSPACE || k==KEY_DELETE) line.remove(k==KEY_DELETE,ctrl);
        else if(k==KEY_LEFT || k==KEY_RIGHT) line.move(k==KEY_LEFT?-1:1,shift,ctrl);
        else if(k==KEY_HOME || k==KEY_END) line.move(k==KEY_HOME?-2:2,shift,false);
        else return false;
        changed(); return true;
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { if(store.cancel()) ScreenCompat.set(minecraft,null); }
    @Override public void removed() {
        store.savePreferences();
        if(focus==1) minecraft.onTextInputFocusChange(this,false); // modern-ime
        if(texture!=null) minecraft.getTextureManager().release(ID);
        canvas=background=null; texture=null;
    }
}
