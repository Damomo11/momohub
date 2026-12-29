package dev.momohub.assist.runtime;

import static dev.momohub.Texts.t;

import dev.momohub.platform.ScreenCompat;
import dev.momohub.assist.BeaconPlan;
import dev.momohub.vault.runtime.VaultClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

record BeaconOverlay(GuiGraphicsExtractor g,GameRenderer renderer,Vec3 eye,Vector3f forward) {
    static void draw(Minecraft client,GuiGraphicsExtractor g,BeaconBuild plan,boolean active) {
        if(ScreenCompat.hidden(client) || ScreenCompat.current(client)!=null || client.level!=plan.world) return;
        var renderer=client.gameRenderer;
        var camera=ScreenCompat.camera(renderer);
        if(!camera.isInitialized()) return;
        var overlay=new BeaconOverlay(g,renderer,camera.position(),new Vector3f(camera.forwardVector()));
        for(int y=0;y<=BeaconPlan.LEVELS;y++) {
            if(active && y<plan.layer) continue;
            overlay.box(plan.center.above(y),BeaconPlan.LEVELS-y,y==plan.layer?0xAC53EAC6:0x526FCFFF);
        }
        if(plan.obstruction!=null) overlay.box(plan.obstruction,0,0xFFFF6459);
        else if(plan.target!=null) overlay.box(plan.target,0,0xFFFFCC58);
        var font=client.font;
        String title=active?t("beacon.progress_title","信标 · %s",plan.layer==4?t("ui.top","顶部"):t("beacon.layer","第 %s 层",plan.layer+1))
            +" · "+(BeaconPlan.BASE.size()-plan.remaining)+"/164":t("ui.full_beacon_9_9_base_5_blocks_high","满级信标 · 9×9 底面 · 高 5 格");
        String info=plan.status+(plan.warning || active?"":t("ui.middle_click_to_start"," · 中键开工"));
        int y=Math.max(8,g.guiHeight()-85);
        g.text(font,title,(g.guiWidth()-font.width(title))/2,y,0xFFAAFFEB,true);
        g.text(font,info,(g.guiWidth()-font.width(info))/2,y+12,plan.warning?0xFFFFA28F:0xFFFFFFFF,true);
    }

    private void box(BlockPos center,int radius,int color) {
        double x=center.getX()-radius,y=center.getY(),z=center.getZ()-radius,w=radius*2+1;
        Vec3[] corners={new Vec3(x,y,z),new Vec3(x+w,y,z),new Vec3(x+w,y,z+w),new Vec3(x,y,z+w)};
        for(int i=0;i<4;i++) {
            var a=corners[i];
            var b=corners[(i+1)%4];
            line(a,b,color);
            line(a,a.add(0,1,0),color);
            line(a.add(0,1,0),b.add(0,1,0),color);
        }
    }

    private void line(Vec3 a,Vec3 b,int color) {
        VaultClient.drawWorldLine(g,renderer,eye,forward,a,b,g.guiWidth(),g.guiHeight(),color);
    }
}
