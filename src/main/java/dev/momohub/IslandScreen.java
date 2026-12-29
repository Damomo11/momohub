package dev.momohub;

import static dev.momohub.Texts.t;

import dev.momohub.platform.ScreenCompat;
import dev.momohub.ui.HubScreen;
import dev.momohub.ui.IslandArt;
import dev.momohub.plugin.*;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.LevelResource;
import java.awt.image.BufferedImage;
import static dev.momohub.ui.IslandArt.*;
import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT;
import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_MIDDLE;

public final class IslandScreen extends Screen {
    private static final Identifier ID=Identifier.fromNamespaceAndPath("momohub","island");
    private static Plugins plugins;
    private static BufferedImage canvas;
    private static DynamicTexture texture;
    private static int offset,hover=-1,lastHover,lastOffset,angle,dist,version;
    private static boolean expanded,animating;
    private static float left,scale;
    private static long start,closing,lastDraw;
    private static Navigator previous;
    private static Object level;
    private double dragY;
    private int dragStart;
    private boolean dragging;

    private IslandScreen() { super(Component.literal("MomoHub")); }
    public static void register(Plugins manager) {
        plugins=manager;
        HudElementRegistry.addLast(ID,(g,delta)->{
            var client=Minecraft.getInstance();
            if(ScreenCompat.current(client)==null || ScreenCompat.current(client) instanceof ChatScreen) draw(g,client,false);
        });
        ScreenEvents.AFTER_INIT.register((client,screen,w,h)->{
            if(screen instanceof ChatScreen) ScreenMouseEvents.allowMouseClick(screen).register((view,e)->{
                if(visible() && e.button()==MOUSE_BUTTON_LEFT && e.x()>=left && e.x()<=left+WIDTH*scale && e.y()>=5 && e.y()<=5+HEADER*scale) {
                    ScreenCompat.set(client,new IslandScreen());
                    return false;
                }
                return true;
            });
        });
    }
    private static boolean visible() {
        var nav=plugins.tracking();
        return nav!=null && nav.island() && !nav.stops().isEmpty();
    }
    public static void tick(Minecraft client,Plugins data,boolean open) {
        if(client.player==null || client.level==null) {
            if(level!=null) { level=null;data.position("","",0,0);release(client); }
            data.pump();return;
        }
        String host=data.server;
        if(level!=client.level) {
            level=client.level;
            var server=client.getCurrentServer();
            var local=client.getSingleplayerServer();
            host=local!=null?"local:"+local.getWorldPath(LevelResource.ROOT).normalize().getFileName():
                server==null?"":server.ip.toLowerCase(java.util.Locale.ROOT);
        }
        data.position(host,client.level.dimension().identifier().toString(),client.player.getX(),client.player.getZ());
        var nav=data.tracking();
        if(open && nav!=null && !nav.stops().isEmpty()) {
            nav.island(true);ScreenCompat.set(client,new IslandScreen());
        }
        if(!visible() && ScreenCompat.current(client) instanceof IslandScreen) ScreenCompat.set(client,null);
        if(!visible() && texture!=null) {
            if(closing==0) closing=System.nanoTime();
            if(System.nanoTime()-closing>250000000L) release(client);
        }
    }
    private static void release(Minecraft client) {
        if(texture!=null) client.getTextureManager().release(ID);
        texture=null;canvas=null;previous=null;closing=0;
    }
    private static void draw(GuiGraphicsExtractor g,Minecraft client,boolean expand) {
        long now=System.nanoTime();
        if(visible()) {
            var nav=plugins.tracking();
            var first=nav.display(nav.stops().getFirst());
            int a=Math.round(client.player.getYRot()),d=(int)Math.round(first.distance(plugins.x,plugins.z));
            if(previous!=nav || expanded!=expand || closing!=0) {
                start=now;previous=nav;expanded=expand;closing=0;version=-1;offset=0;
            }
            if(!expand) hover=-1;
            offset=Math.clamp(offset,0,Math.max(0,nav.stops().size()-MAX));
            double morph=1-Math.pow(1-Math.min(1,(now-start)/280000000.0),3);
            if(texture==null || version!=plugins.revision || (animating || morph<1) && now-lastDraw>=16000000L || lastHover!=hover || lastOffset!=offset ||
                ((a!=angle || d!=dist) && now-lastDraw>=16000000L)) {
                int h=height(expand?nav.stops().size():0);
                if(texture==null || canvas.getHeight()!=h*2) {
                    if(texture!=null) client.getTextureManager().release(ID);
                    canvas=new BufferedImage(WIDTH*2,h*2,BufferedImage.TYPE_INT_ARGB);
                    texture=HubScreen.createTexture("MomoHub island",WIDTH*2,h*2);
                    client.getTextureManager().register(ID,texture);
                }
                var displayed=nav.projected()?nav.stops().stream().map(nav::display).toList():nav.stops();
                IslandArt.draw(canvas,displayed,plugins.x,plugins.z,a,offset,hover,expand,morph,
                    nav.projected()?(Navigator.NETHER.equals(plugins.dimension)?t("ui.nether","下界"):t("ui.overworld","主世界")):"");
                animating=morph<1;
                HubScreen.upload(canvas,texture);
                version=plugins.revision;angle=a;dist=d;lastHover=hover;lastOffset=offset;lastDraw=now;
            }
        } else {
            if(texture==null) return;
            if(closing==0) closing=now;
        }
        double t=closing==0?1-Math.pow(1-Math.min(1,(now-start)/235000000.0),3):1-Math.pow(Math.min(1,(now-closing)/170000000.0),2);
        if(t<=0) return;
        int h=canvas.getHeight()/2;
        float fit=Math.min((g.guiWidth()-12f)/WIDTH,(g.guiHeight()-12f)/h);
        scale=Math.min(fit,expand?(float)(0.52+0.30*t):0.52f)*(expand?1f:(float)(0.85+0.15*t));
        left=(g.guiWidth()-WIDTH*scale)/2;
        g.pose().pushMatrix();
        g.pose().translate(left,(float)(5-(closing!=0 || !expand?42:0)*(1-t))).scale(scale);
        var sampler=RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        g.blit(texture.getTextureView(),sampler,0,0,WIDTH,h,0f,1f,0f,1f);
        g.pose().popMatrix();
    }
    private int hit(double mx,double my) {
        if(scale<=0) return -1;
        return IslandArt.hit((mx-left)/scale,(my-5)/scale,plugins.tracking().stops().size()-offset);
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta) {
        if(!visible()) return;
        hover=hit(mx,my);
        draw(g,minecraft,true);
    }
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float delta) {}
    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean mouseClicked(MouseButtonEvent event,boolean twice) {
        if(!visible() || minecraft.player==null) return false;
        int hit=hit(event.x(),event.y());
        if(event.button()==MOUSE_BUTTON_MIDDLE && hit>=0) {
            dragging=true;dragY=event.y();dragStart=offset;
            return true;
        }
        if(event.button()!=MOUSE_BUTTON_LEFT) return false;
        var nav=plugins.tracking();
        if(hit==-3) nav.island(false);
        if(hit<0) onClose();
        else if(hit>=COPY_HIT) {
            var point=nav.stops().get(offset+hit-COPY_HIT);
            var coords=nav.clipboardCoords(point,minecraft.player.blockPosition().getY());
            minecraft.keyboardHandler.setClipboard(coords);
            ScreenCompat.overlay(minecraft,Component.literal(t("plugin.coords_copied","已复制坐标 %s",coords)),false);
        }
        else if(hit>=SKIP_HIT) nav.skip(nav.stops().get(offset+hit-SKIP_HIT));
        else nav.first(nav.stops().get(offset+hit));
        return true;
    }
    @Override public boolean mouseDragged(MouseButtonEvent event,double dx,double dy) {
        if(!visible() || !dragging || event.button()!=MOUSE_BUTTON_MIDDLE) return false;
        int rows=(int)Math.round((dragY-event.y())/(ROW*scale));
        offset=Math.clamp(dragStart+rows,0,Math.max(0,plugins.tracking().stops().size()-MAX));
        return true;
    }
    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if(event.button()!=MOUSE_BUTTON_MIDDLE || !dragging) return false;
        dragging=false;
        return true;
    }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        if(visible()) offset=Math.clamp(offset-(int)Math.signum(vertical),0,Math.max(0,plugins.tracking().stops().size()-MAX));
        return true;
    }
}
