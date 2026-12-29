package com.autocarpet;

import static dev.momohub.Texts.t;

import com.autocarpet.carto.CartoItems;
import com.autocarpet.carto.CartographerModule;
import com.autocarpet.carto.CartographerModule.State;
import com.autocarpet.util.Chat;
import com.autocarpet.util.InvUtils;
import dev.momohub.carpet.MapImageCheck;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapId;

import static dev.momohub.carpet.MapImageCheck.SIZE;

/** Intercept only the initial DRAW -> LOCK transition, never the lock-result ID change. */
final class MapReview {
    private static final int MAX_RETRIES=3;
    // The three bundled Cartographer builds share these private fields. Keep optional
    // Litematica types out of the main mod's compile and runtime dependencies.
    private static final VarHandle TASK_MAP=field("taskMapId");
    private static final VarHandle SCHEMATIC=field("schematicWorld");
    private static final VarHandle STATE=field("state");

    private static VarHandle field(String name) {
        try {
            var type=CartographerModule.class;
            return MethodHandles.privateLookupIn(type,MethodHandles.lookup()).unreflectVarHandle(type.getDeclaredField(name));
        } catch(ReflectiveOperationException ex) {
            throw new ExceptionInInitializerError(ex);
        }
    }

    private final CartographerModule module;
    private MapImageCheck check;
    private MapId id;
    private int retries;
    private boolean missing;

    MapReview(CartographerModule module) { this.module=module; }

    void reset() {
        check=null;
        id=null;
        retries=0;
        missing=false;
    }

    void begin() {
        id=(MapId)TASK_MAP.get(module);
        var schematic=(BlockGetter)SCHEMATIC.get(module);
        var center=module.debugMapCenter();
        if(id==null || schematic==null || center==null) {
            stop(t("carpet.map_invalid","无法读取本次地图或投影，已停止制图"));
            return;
        }
        byte[] pixels=new byte[SIZE*SIZE];
        var pos=new BlockPos.MutableBlockPos();
        boolean hasCarpet=false;
        for(int z=0;z<SIZE;z++) for(int x=0;x<SIZE;x++) {
            pos.set(center.getX()-SIZE/2+x,center.getY(),center.getZ()-SIZE/2+z);
            var state=schematic.getBlockState(pos);
            if(state.isAir() || !CartoItems.isCarpet(state.getBlock().asItem())) continue;
            pixels[x+SIZE*z]=state.getMapColor(schematic,pos).getPackedId(MapColor.Brightness.NORMAL);
            hasCarpet=true;
        }
        if(!hasCarpet) {
            stop(t("carpet.no_carpet","投影中没有可校验的地毯，已停止制图"));
            return;
        }
        check=new MapImageCheck(pixels);
    }

    private void stop(String reason) {
        Chat.error(reason);
        reset();
        if(module.isEnabled()) module.toggle();
    }

    boolean waiting(boolean screenOpen) {
        if(check==null) return false;
        var mc=Minecraft.getInstance();
        var player=mc.player;
        if(screenOpen || mc.isPaused() || !(player.containerMenu instanceof InventoryMenu)
            || !player.containerMenu.getCarried().isEmpty()) return true;
        // A stack of empty maps leaves the filled map in another slot. Vanilla updates
        // the terrain only while the player holds the map.
        if(!id.equals(player.getMainHandItem().get(DataComponents.MAP_ID))
            && !id.equals(player.getOffhandItem().get(DataComponents.MAP_ID))) {
            for(int i=0;i<36;i++) {
                if(id.equals(player.getInventory().getItem(i).get(DataComponents.MAP_ID))) {
                    InvUtils.swapWithSelected(i);
                    return true;
                }
            }
            if(!missing) Chat.warning(t("carpet.return_map","找不到本次绘制的地图，请放回背包"));
            missing=true;
            return true;
        }
        missing=false;
        var data=mc.level.getMapData(id);
        boolean first=check.differences()==0;
        var decision=check.inspect(data!=null && data.scale==0?data.colors:null,System.nanoTime()/1_000_000L);
        switch(decision) {
            case LOCK -> {
                if(!first) Chat.info(t("carpet.map_verified","地图已同步，校验通过，继续锁图"));
                reset();
                return false;
            }
            case WAIT -> {
                if(first) Chat.warning(retries<MAX_RETRIES?
                    t("carpet.wait_redraw","地图尚未同步或与投影不符，5 秒后仍有差异将换空地图重绘"):
                    t("carpet.wait_stop","地图尚未同步或与投影不符，5 秒后仍有差异将停机并保留投影文件"));
            }
            case REDRAW -> {
                if(retries>=MAX_RETRIES) {
                    stop(t("carpet.redraw_failed","重绘 %s 次仍未通过校验，已停机并保留投影文件，请检查平台和服务器同步",MAX_RETRIES));
                    return true;
                }
                String reason=check.differences()<0?t("carpet.map_missing","未收到地图数据"):
                    t("carpet.pixel_mismatch","%s 个像素与投影不符",check.differences());
                Chat.warning(t("carpet.redraw","%s，保留旧图并换空地图重绘（第 %s 次）",reason,++retries));
                // DRAW snapshots all existing IDs before using another empty map and
                // enters SUPPLY itself when none remain. Keep the active projection.
                TASK_MAP.set(module,(MapId)null);
                STATE.set(module,State.DRAW);
                check=null;
                id=null;
            }
        }
        return true;
    }
}
