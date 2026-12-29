package dev.momohub.ui;

import static dev.momohub.Texts.t;

import dev.momohub.platform.ScreenCompat;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import dev.momohub.Preferences;
import dev.momohub.update.Updates;
import dev.momohub.Keys;
import dev.momohub.Chords;
import java.util.LinkedHashSet;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.*;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryUtil;
import java.awt.image.BufferedImage;
import java.awt.Rectangle;
import dev.momohub.platform.TextureCompat;
import java.nio.IntBuffer;
import static com.mojang.blaze3d.platform.InputConstants.*;

public class HubScreen extends Screen {
    private static final Identifier ID=Identifier.fromNamespaceAndPath("momohub","panel");
    private static final Identifier SNOW_ID=Identifier.fromNamespaceAndPath("momohub","snowflakes");
    protected final Hub hub;
    private final Map<String,net.minecraft.world.item.ItemStack> itemIcons=new java.util.HashMap<>();
    private final Screen parent;
    private final Preferences prefs;
    private DynamicTexture texture,snow;
    private BufferedImage canvas;
    private net.minecraft.locale.Language language;
    private final LinkedHashSet<String> chord=new LinkedHashSet<>();
    private final Chords closing=new Chords();
    private boolean imeFocused;
    private net.minecraft.client.gui.components.IMEPreeditOverlay preedit; // modern-ime
    private long opened;
    private float left,top,scale;

    public HubScreen(Screen parent, Preferences prefs, Updates updates) {
        super(Component.literal("MomoHub"));
        this.parent=parent;
        this.prefs=prefs;
        hub=new Hub(prefs,updates,this::onClose,text->minecraft.keyboardHandler.setClipboard(text));
        language=net.minecraft.locale.Language.getInstance();
        // legacy-ime: hub.enableSystemInput(this::systemInput);
    }

    public void openPlugin(String id) { hub.openPlugin(id); }

    public void bind(String id,java.util.function.Function<Screen,Screen> factory) {
        hub.bind(id,()->ScreenCompat.set(minecraft,factory.apply(this)));
    }

    public void bindForm(String id,ConfigForm form) {
        hub.bindForm(id,form);
    }

    @Override protected void init() {
        hub.cancelDrag();
        if(opened==0) opened=System.nanoTime();
        layout();
    }

    private void layout() {
        double fit=Math.min(width/(double)Hub.CANVAS_W,height/(double)Hub.CANVAS_H);
        double t=Math.min(1,(System.nanoTime()-opened)/170_000_000.0);
        scale=(float)(fit*0.965*prefs.scale/100.0*(1-0.055*Math.pow(1-t,3)));
        left=(width-Hub.CANVAS_W*scale)/2;
        top=(height-Hub.CANVAS_H*scale)/2;
    }

    private int x(double mouse) { return (int)Math.floor((mouse-left)/scale)-Hub.PAD; }
    private int y(double mouse) { return (int)Math.floor((mouse-top)/scale)-Hub.PAD; }

    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float tick) {
        if(minecraft.level==null) extractPanorama(g,tick);
        extractBlurredBackground(g);
        g.fill(0,0,width,height,0x89101523);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float tick) {
        var selectedLanguage=net.minecraft.locale.Language.getInstance();
        if(language!=selectedLanguage) {
            language=selectedLanguage;
            hub.refreshTranslations();
        }
        layout();
        if(!minecraft.isWindowActive()) {
            hub.cancelDrag();
            chord.clear();
            closing.clear();
        }
        updateIme();
        hub.move(x(mx),y(my));
        if(hub.overGrip()) g.requestCursor(CursorTypes.RESIZE_ALL);
        else if(hub.overInput()) g.requestCursor(CursorTypes.IBEAM);
        else if(hub.overControl()) g.requestCursor(CursorTypes.POINTING_HAND);
        // Rasterize at window density, independently of Minecraft's interface scale.
        double density=Math.clamp(0.965*Math.min(minecraft.getWindow().getWidth()/(double)Hub.CANVAS_W,
            minecraft.getWindow().getHeight()/(double)Hub.CANVAS_H),1.0,2.0);
        int w=(int)Math.round(Hub.CANVAS_W*density), h=(int)Math.round(Hub.CANVAS_H*density);
        boolean resize=canvas==null || canvas.getWidth()!=w || canvas.getHeight()!=h;
        if(resize) {
            release();
            canvas=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
            texture=createTexture("MomoHub panel",w,h);
            minecraft.getTextureManager().register(ID,texture);
        }
        if(resize || hub.needsPaint()) {
            upload(canvas,texture,hub.paintRegion(canvas));
        }
        g.pose().pushMatrix();
        g.pose().translate(left,top).scale(scale);
        var sampler=RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        g.blit(texture.getTextureView(),sampler,0,0,Hub.CANVAS_W,Hub.CANVAS_H,0f,1f,0f,1f);
        for(var icon:hub.itemIcons()) {
            var stack=itemIcons.computeIfAbsent(icon.id(),id->{
                var item=net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(Identifier.tryParse(id));
                var result=new net.minecraft.world.item.ItemStack(item);
                if(id.equals("minecraft:tipped_arrow")) result.set(net.minecraft.core.component.DataComponents.POTION_CONTENTS,
                    new net.minecraft.world.item.alchemy.PotionContents(net.minecraft.world.item.alchemy.Potions.POISON));
                return result;
            });
            g.pose().pushMatrix();
            g.pose().translate(Hub.PAD+icon.x()-11,Hub.PAD+icon.y()-11).scale(22f/16);
            g.item(stack,0,0);
            g.pose().popMatrix();
        }
        if(hub.caretVisible()) {
            int cx=Hub.PAD+hub.caretX(),cy=Hub.PAD+hub.caretY();
            g.fill(cx,cy-11,cx+2,cy+11,0xFF2167BC);
        }
        if(hub.snowVisible()) {
            if(snow==null) {
                BufferedImage atlas=Snowfall.atlas();
                snow=createTexture("MomoHub snow",atlas.getWidth(),atlas.getHeight());
                minecraft.getTextureManager().register(SNOW_ID,snow);
                upload(atlas,snow);
            }
            g.pose().translate(Hub.PAD,Hub.PAD);
            Snowfall.frame((System.nanoTime()-opened)*1e-9,(x,y,size,layer,level)->{
                g.pose().pushMatrix();
                g.pose().translate(x,y);
                g.blit(snow.getTextureView(),sampler,0,0,size,size,
                    (float)level/Snowfall.LEVELS,(float)(level+1)/Snowfall.LEVELS,
                    (float)layer/Snowfall.LAYERS,(float)(layer+1)/Snowfall.LAYERS);
                g.pose().popMatrix();
            });
        }
        g.pose().popMatrix();
        if(preedit!=null && hub.typing()) { // modern-ime
            preedit.updateInputPosition((int)(left+(Hub.PAD+hub.caretX())*scale),(int)(top+(Hub.PAD+hub.caretY())*scale)); // modern-ime
            g.setPreeditOverlay(preedit); // modern-ime
        } // modern-ime
    }

    public static DynamicTexture createTexture(String label,int w,int h) {
        return new DynamicTexture(label,w,h,true);
    }

    public static void upload(BufferedImage image,DynamicTexture target) {
        upload(image,target,new Rectangle(0,0,image.getWidth(),image.getHeight()));
    }

    public static void upload(BufferedImage image,DynamicTexture target,Rectangle region) {
        if(region.isEmpty()) return;
        int w=image.getWidth(),h=image.getHeight();
        IntBuffer pixels=MemoryUtil.memIntBuffer(target.getPixels().getPointer(),w*h);
        PanelPixels.convert(image,pixels,region);
        if(region.width==w && region.height==h) target.upload();
        else TextureCompat.upload(target,PanelPixels.pack(pixels,w,region),region);
    }

    private static int button(MouseButtonEvent event) {
        return switch(event.button()) {
            case MOUSE_BUTTON_LEFT -> 0;
            case MOUSE_BUTTON_RIGHT -> 1;
            case MOUSE_BUTTON_MIDDLE -> 2;
            default -> -1;
        };
    }

    @Override public boolean mouseClicked(MouseButtonEvent e,boolean doubleClick) {
        chord.clear();
        closing.clear();
        boolean handled=hub.click(x(e.x()),y(e.y()),button(e),doubleClick,e.hasShiftDown());
        updateIme();
        return handled;
    }

    @Override public boolean mouseDragged(MouseButtonEvent e,double dx,double dy) {
        return hub.drag(x(e.x()),y(e.y()),button(e));
    }

    @Override public boolean mouseReleased(MouseButtonEvent e) {
        return hub.release(x(e.x()),y(e.y()),button(e));
    }

    @Override public boolean mouseScrolled(double mx,double my,double horizontal,double vertical) {
        return hub.scroll(x(mx),y(my),vertical);
    }

    private Map<String,String> menuKey() {
        String value=prefs.shortcuts.get("hub");
        return value==null?Map.of():Map.of("hub",value);
    }

    @Override public boolean keyReleased(KeyEvent e) {
        String key=Keys.name(e.key());
        if(hub.recording()) {
            if(chord.contains(key)) {
                hub.capture(Chords.format(chord));
                chord.clear();
            }
            return true;
        }
        closing.release(key,menuKey());
        if(!closing.drain().isEmpty() && !hub.typing()) { onClose(); return true; }
        return super.keyReleased(e);
    }
    @Override public boolean keyPressed(KeyEvent e) {
        int key=e.key();
        if(hub.contextOpen()) {
            if(key==KEY_ESCAPE) hub.escape();
            else if(key==KEY_RETURN || key==KEY_NUMPADENTER) hub.enter();
            else if(key==KEY_TAB || key==KEY_DOWN || key==KEY_UP)
                hub.tab(key==KEY_UP || e.hasShiftDown()?-1:1);
            return true;
        }
        if(hub.holding()) {
            if(key==KEY_ESCAPE) hub.cancelDrag();
            return true;
        }
        if(hub.recording()) {
            closing.clear();
            if(key==KEY_ESCAPE) { chord.clear(); hub.escape(); }
            else if(key==KEY_DELETE || key==KEY_BACKSPACE) { chord.clear(); hub.capture("reset"); }
            else {
                String name=Keys.name(key);
                if(name.isEmpty()) { chord.clear(); hub.capture(""); }
                else {
                    if(chord.isEmpty() && !name.startsWith("左") && !name.startsWith("右")) {
                        if(e.hasControlDown()) chord.add("Ctrl");
                        if(e.hasAltDown()) chord.add("Alt");
                        if(e.hasShiftDown()) chord.add("Shift");
                    }
                    chord.add(name);
                    hub.previewKeys(Chords.format(chord));
                }
            }
            return true;
        }
        if(!hub.typing() && prefs.shortcuts.containsKey("hub")) {
            closing.press(Keys.name(key),menuKey());
            if(!closing.drain().isEmpty()) { onClose(); return true; }
        } else closing.clear();
        boolean ctrl=e.hasControlDown(),shift=e.hasShiftDown();
        if(key==KEY_ESCAPE) hub.escape();
        else if(key==KEY_TAB) hub.tab(shift?-1:1);
        else if(key==KEY_RETURN || key==KEY_NUMPADENTER) hub.enter();
        else if(key==KEY_F && ctrl) hub.search();
        else if(key==KEY_SLASH && !hub.typing()) hub.search();
        else if(hub.typing()) {
            if(key==KEY_BACKSPACE || key==KEY_DELETE) hub.erase(key==KEY_DELETE,ctrl);
            else if(key==KEY_LEFT || key==KEY_RIGHT) hub.cursor(key==KEY_LEFT?-1:1,shift,ctrl);
            else if(key==KEY_HOME || key==KEY_END) hub.cursor(key==KEY_HOME?-2:2,shift,false);
            else if(ctrl && key==KEY_A) hub.selectAll();
            else if(ctrl && key==KEY_V) hub.type(minecraft.keyboardHandler.getClipboard());
            else if(ctrl && (key==KEY_C || key==KEY_X) && !hub.copy().isEmpty()) {
                minecraft.keyboardHandler.setClipboard(hub.copy());
                if(key==KEY_X) hub.cut();
            } else if(ctrl && (key==KEY_Z || key==KEY_Y)) hub.undo(key==KEY_Y || shift);
        }
        else if(key==KEY_LEFT || key==KEY_RIGHT) hub.arrow(key==KEY_LEFT?-1:1);
        else if(key==KEY_SPACE) hub.enter();
        else return super.keyPressed(e);
        return true;
    }

    private void updateIme() {
        boolean focused=hub.typing() && minecraft.isWindowActive();
        if(imeFocused==focused) return;
        imeFocused=focused;
        minecraft.onTextInputFocusChange(this,focused); // modern-ime
    }

    @Override public boolean preeditUpdated(PreeditEvent event) { // modern-ime
        preedit=event==null || event.fullText().isEmpty()?null: // modern-ime
            new net.minecraft.client.gui.components.IMEPreeditOverlay(event,font,width-16); // modern-ime
        return hub.typing(); // modern-ime
    } // modern-ime

    private void systemInput() {
        if(java.awt.GraphicsEnvironment.isHeadless()) return;
        String initial=hub.inputText();
        javax.swing.SwingUtilities.invokeLater(()->{
            var field=new javax.swing.JTextField(initial,24);
            field.enableInputMethods(true);
            var pane=new javax.swing.JOptionPane(field,javax.swing.JOptionPane.PLAIN_MESSAGE,
                javax.swing.JOptionPane.OK_CANCEL_OPTION);
            var dialog=pane.createDialog(t("ui.search_structures_or_biomes","搜索结构或群系"));
            dialog.setAlwaysOnTop(true);
            field.addActionListener(event->pane.setValue(javax.swing.JOptionPane.OK_OPTION));
            javax.swing.SwingUtilities.invokeLater(field::requestFocusInWindow);
            dialog.setVisible(true);
            dialog.dispose();
            if(Integer.valueOf(javax.swing.JOptionPane.OK_OPTION).equals(pane.getValue()))
                minecraft.execute(()->{
                    if(hub.pluginInput()) {
                        hub.selectAll();
                        if(field.getText().isEmpty()) hub.erase(false,false);
                        else hub.type(field.getText());
                    }
                });
        });
    }

    @Override public boolean charTyped(CharacterEvent e) {
        if(!hub.typing() || !e.isAllowedChatCharacter()) return false;
        if(e.codepoint()!='/' || hub.editingText() || hub.pluginInput()) hub.type(e.codepointAsString());
        preedit=null; // modern-ime
        return true;
    }

    @Override public boolean isPauseScreen() { return parent!=null; }
    @Override public void onClose() { ScreenCompat.set(minecraft,parent); }
    @Override public void removed() {
        if(imeFocused) minecraft.onTextInputFocusChange(this,false); // modern-ime
        imeFocused=false;
        hub.cancelDrag();
        release();
    }
    private void release() {
        if(texture!=null) minecraft.getTextureManager().release(ID);
        if(snow!=null) minecraft.getTextureManager().release(SNOW_ID);
        snow=null;
        texture=null;
        canvas=null;
    }
}

