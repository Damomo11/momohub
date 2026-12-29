package dev.momohub.vault.runtime;

import static dev.momohub.Texts.t;

import dev.momohub.platform.ScreenCompat;
import dev.momohub.Preferences;
import dev.momohub.vault.VaultColors;
import dev.momohub.vault.VaultGeometry;
import dev.momohub.vault.VaultKey;
import dev.momohub.vault.VaultOptions;
import dev.momohub.vault.VaultRoute;
import dev.momohub.vault.VaultStorage;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientBlockEntityEvents;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.vault.VaultBlockEntity;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.VaultBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** 宝库追踪 client scanner and HUD renderer, ported from ominous-vault-track. */
public final class VaultClient {
    private static final int REFRESH_CHECK_TICKS = 20 * 30;
    private static final float LINE_WIDTH = 2.0F;
    private static final float BOX_EXPAND = 0.015F;
    private static final double NEAR_DEPTH = 0.05;
    private static final Identifier OVERLAY_ID = Identifier.fromNamespaceAndPath("momohub", "vault_overlay");

    private static Preferences prefs;
    private static VaultStorage storage;
    private static java.util.UUID account;
    private static boolean registered;
    // Fabric supplies block entities as chunks arrive, including distant loaded chunks.
    // Keep just the vaults so changing range or enabling the overlay needs no rescan.
    private static final Map<BlockPos, Tracked> loaded=new HashMap<>();
    record Tracked(VaultBlockEntity entity,VaultKey key) {}
    private static final VaultAutomation automation=new VaultAutomation();
    private static final ExecutorService planner=Executors.newSingleThreadExecutor(
        Thread.ofPlatform().daemon().priority(Thread.MIN_PRIORITY).name("MomoHub vault path").factory());
    private static VaultRoute planning;
    private static Future<?> search;
    private static List<VaultKey> route=List.of();
    private static Vec3 routeOrigin=Vec3.ZERO;
    private static final Set<VaultKey> earlyClicks=new HashSet<>();
    private static ClientLevel indexedWorld;
    private static String server,dimension;
    private static int refreshTicks;
    private static List<String> cachedIds;
    private static List<Item> cachedItems=List.of();

    private VaultClient() {}

    public static void configure(Preferences preferences) {
        prefs = preferences;
        prefs.calculateVaultPath=VaultClient::calculatePath;
        prefs.clearVaultPath=VaultClient::clearPath;
        prefs.resetNearbyVaults=VaultClient::resetNearby;
        worldChanged(null);
        refreshTicks = REFRESH_CHECK_TICKS;
        if (registered) return;
        registered = true;
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(c->{
            if(storage!=null) storage.close();
        });
        ClientBlockEntityEvents.BLOCK_ENTITY_LOAD.register(VaultClient::track);
        ClientBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register(VaultClient::untrack);
        ClientTickEvents.END_CLIENT_TICK.register(VaultClient::tick);
        UseBlockCallback.EVENT.register(VaultClient::onUseBlock);
        HudElementRegistry.addLast(OVERLAY_ID, VaultClient::renderHud);
    }

    private static VaultOptions options() {
        return prefs.vaultOptions();
    }

    private static boolean enabled() {
        return prefs != null && prefs.active("vault");
    }

    private static void selectAccount(Player player) {
        if(player.getUUID().equals(account)) return;
        if(storage!=null) storage.close();
        clearPath();
        automation.reset();
        prefs.automation.release(dev.momohub.Automation.Task.VAULT);
        account=player.getUUID();
        storage=VaultStorage.forPlayer(FabricLoader.getInstance().getConfigDir(),account);
        refreshTicks=1;
    }

    private static void resetNearby() {
        var client=Minecraft.getInstance();
        if(client.player==null || client.level==null || indexedWorld!=client.level) {
            ScreenCompat.overlay(client,Component.literal(t("common.join_world","请先进入世界")),false);
            return;
        }
        selectAccount(client.player);
        var pos=client.player.blockPosition();
        int radius=options().resetRadius;
        int count=storage.resetNearby(server,dimension,pos.getX(),pos.getY(),pos.getZ(),radius);
        automation.resetNearby(pos,radius);
        ScreenCompat.overlay(client,Component.literal(t("vault.reset_result","已重置本号 %s 格内的 %s 条本地宝库记录",radius,count)),false);
    }

    private static void worldChanged(ClientLevel world) {
        if(indexedWorld==world) return;
        indexedWorld=world;
        loaded.clear();
        clearPath();
        automation.reset();
        prefs.automation.release(dev.momohub.Automation.Task.VAULT);
        if(world!=null) {
            server=serverKey(Minecraft.getInstance());
            dimension=dimensionKey(world);
        }
    }

    private static void track(BlockEntity entity,ClientLevel level) {
        if(!(entity instanceof VaultBlockEntity vault)) return;
        worldChanged(level);
        BlockPos pos=vault.getBlockPos();
        var key=new VaultKey(server,dimension,pos.getX(),pos.getY(),pos.getZ());
        loaded.put(pos,new Tracked(vault,key));
    }

    private static void untrack(BlockEntity entity,ClientLevel level) {
        if(level!=indexedWorld || !(entity instanceof VaultBlockEntity)) return;
        var entry=loaded.get(entity.getBlockPos());
        if(entry!=null && entry.entity()==entity) loaded.remove(entity.getBlockPos());
    }

    public static void tick(Minecraft client) {
        worldChanged(client.level);
        if(client.player!=null && client.level!=null) selectAccount(client.player);
        if(!enabled() || client.player==null) clearPath();
        if(client.level!=null && client.player!=null && --refreshTicks<=0) {
            refreshTicks=REFRESH_CHECK_TICKS;
            storage.applyRefresh(options(),server,dimension,System.currentTimeMillis());
        }
        automation.tick(client,enabled() && !prefs.active("soul"),options(),loaded.values(),storage,prefs.automation);
    }

    private static void stopSearch() {
        planning=null;
        if(search!=null) search.cancel(true);
        search=null;
        earlyClicks.clear();
    }

    private static void clearPath() {
        stopSearch();
        route=List.of();
    }

    private static void calculatePath() {
        var client=Minecraft.getInstance();
        clearPath();
        var cameraEntity=client.getCameraEntity();
        if(!enabled() || client.player==null || cameraEntity==null || indexedWorld!=client.level) {
            ScreenCompat.overlay(client,Component.literal(
                !enabled()?t("ui.enable_vault_tracking_first","请先开启宝库追踪"):t("common.join_world","请先进入世界")),false);
            return;
        }
        selectAccount(client.player);
        var pos=cameraEntity.position();
        VaultOptions config=options();
        int radius=Math.clamp(config.pathRangeBlocks,1,VaultOptions.MAX_PATH_RANGE_BLOCKS);
        var stops=loaded.values().stream()
            .filter(target->VaultGeometry.inHorizontalRange(target.key(),pos.x,pos.z,radius))
            .filter(target->showTarget(target,config))
            .map(Tracked::key).toList();
        if(stops.isEmpty()) {
            ScreenCompat.overlay(client,Component.literal(t("vault.no_match_in_radius","水平半径 %s 格内没有符合条件的已加载宝库",radius)),false);
            return;
        }
        routeOrigin=pos;
        var snapshot=new VaultRoute(stops,pos.x,pos.y,pos.z);
        planning=snapshot;
        search=planner.submit(()->{
            var result=snapshot.calculate(preview->client.execute(()->showPath(client,snapshot,preview,false)));
            client.execute(()->showPath(client,snapshot,result,true));
        });
    }

    private static void showPath(Minecraft client,VaultRoute snapshot,List<VaultKey> order,boolean optimal) {
        // A late result must never replace a newer request or reorder the remaining stops.
        if(planning!=snapshot) return;
        route=order.stream().filter(key->!earlyClicks.contains(key)).toList();
        if(!earlyClicks.isEmpty()) {
            stopSearch();
            return;
        }
        if(optimal) stopSearch();
        ScreenCompat.overlay(client,Component.literal(t("vault.route_count","宝库路径 · %s 个 · ",route.size())+
            (optimal?t("ui.shortest_route_found","已求得最短路径"):t("ui.optimizing_right_click_a_vault_to_keep_this_order","正在优化，右键宝库锁定顺序"))),false);
    }

    private static InteractionResult onUseBlock(Player player, Level world, InteractionHand hand, BlockHitResult hit) {
        if (prefs == null || automation.usingKey() || !world.isClientSide() || hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        BlockPos pos = hit.getBlockPos();
        if (!isVault(world.getBlockState(pos))) return InteractionResult.PASS;
        Minecraft client = Minecraft.getInstance();
        if(player!=client.player) return InteractionResult.PASS;
        selectAccount(player);
        VaultKey key = new VaultKey(serverKey(client), dimensionKey(world), pos.getX(), pos.getY(), pos.getZ());
        if(route.contains(key)) {
            stopSearch();
            route=VaultRoute.without(route,key);
        } else if(planning!=null && route.isEmpty() && planning.contains(key)) {
            earlyClicks.add(key);
        }
        storage.exclude(key, System.currentTimeMillis());
        return InteractionResult.PASS;
    }

    private static boolean showTarget(Tracked target,VaultOptions config) {
        return !target.entity().isRemoved()
            && config.accepts(isOminous(target.entity().getBlockState()))
            && (config.excludedMode!=VaultOptions.ExcludedMode.HIDE || !storage.isExcluded(target.key()));
    }

    public static void renderHud(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null || !enabled() || (loaded.isEmpty() && route.isEmpty())) return;
        VaultOptions config = options();
        if (!config.renderTracking) return;
        GameRenderer renderer = client.gameRenderer;
        Camera camera = ScreenCompat.camera(renderer);
        if (!camera.isInitialized()) return;
        Vec3 cameraPos = camera.position();
        Vector3f forward = new Vector3f(camera.forwardVector());
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        if (width <= 0 || height <= 0) return;

        if(client.level!=indexedWorld || !client.player.getUUID().equals(account)) return;
        BlockPos playerPos = client.player.blockPosition();
        long rangeBlocks = VaultOptions.clampRange(config.rangeBlocks);
        boolean renderTracer = shouldRenderTracer(client, config);
        int tracerColor = VaultColors.opaque(config.tracerColor);

        for (Tracked target : loaded.values()) {
            VaultKey key = target.key();
            if (!VaultGeometry.inRange(key, playerPos.getX(), playerPos.getY(), playerPos.getZ(), rangeBlocks)) continue;
            if (!showTarget(target,config)) continue;
            boolean ominous=isOminous(target.entity().getBlockState());
            boolean excluded = storage.isExcluded(key);
            int color = VaultColors.opaque(excluded ? config.excludedColor
                : ominous ? config.ominousColor : config.normalColor);

            double dx=key.x()+0.5-cameraPos.x,dy=key.y()+0.5-cameraPos.y,dz=key.z()+0.5-cameraPos.z;
            double depth=dx*forward.x+dy*forward.y+dz*forward.z;
            if(depth < -1) continue;
            // At long distances a single marker avoids projecting eight subpixel corners.
            if(depth>height/5.0) {
                ScreenPoint center=project(renderer,cameraPos,forward,key.x()+0.5,key.y()+0.5,key.z()+0.5,width,height);
                if(center==null) continue;
                int cx=Math.round(center.x),cy=Math.round(center.y);
                if(cx>-2 && cy>-2 && cx<width+2 && cy<height+2)
                    graphics.fill(cx-2,cy-2,cx+2,cy+2,color);
                if(renderTracer) drawClippedLine(graphics,width*0.5F,height*0.5F,center.x,center.y,
                    LINE_WIDTH,tracerColor,width,height);
                continue;
            }
            ScreenPoint[] corners = new ScreenPoint[8];
            for (int i = 0; i < 8; i++) {
                corners[i] = project(renderer, cameraPos, forward,
                    VaultGeometry.cornerX(i, key.x(), BOX_EXPAND),
                    VaultGeometry.cornerY(i, key.y(), BOX_EXPAND),
                    VaultGeometry.cornerZ(i, key.z(), BOX_EXPAND),
                    width, height);
            }
            for (int[] edge : VaultGeometry.BOX_EDGES) {
                ScreenPoint a = corners[edge[0]];
                ScreenPoint b = corners[edge[1]];
                if (a == null || b == null) continue;
                drawClippedLine(graphics, a.x, a.y, b.x, b.y, LINE_WIDTH, color, width, height);
            }
            if (renderTracer) {
                ScreenPoint center = project(renderer, cameraPos, forward,
                    key.x() + 0.5, key.y() + 0.5, key.z() + 0.5, width, height);
                if (center!=null) {
                    drawClippedLine(graphics, width * 0.5F, height * 0.5F, center.x, center.y,
                        LINE_WIDTH, tracerColor, width, height);
                }
            }
        }
        Vec3 start=routeOrigin;
        for(var key:route) {
            Vec3 end=new Vec3(key.x()+.5,key.y()+.5,key.z()+.5);
            drawWorldLine(graphics,renderer,cameraPos,forward,start,end,width,height,VaultColors.opaque(VaultColors.CYAN));
            start=end;
        }
    }

    public static void drawWorldLine(GuiGraphicsExtractor graphics,GameRenderer renderer,Vec3 cameraPos,
                                     Vector3f forward,Vec3 start,Vec3 end,int width,int height,int color) {
        double startDepth=depth(start,cameraPos,forward);
        double endDepth=depth(end,cameraPos,forward);
        if(startDepth<NEAR_DEPTH && endDepth<NEAR_DEPTH) return;
        if(startDepth<NEAR_DEPTH) {
            start=start.lerp(end,(NEAR_DEPTH-startDepth)/(endDepth-startDepth));
        } else if(endDepth<NEAR_DEPTH) {
            end=end.lerp(start,(NEAR_DEPTH-endDepth)/(startDepth-endDepth));
        }
        // Project both ends of the same world-space segment, even outside the viewport.
        var a=toScreen(renderer.projectPointToScreen(start),width,height);
        var b=toScreen(renderer.projectPointToScreen(end),width,height);
        if(a!=null && b!=null)
            drawClippedLine(graphics,a.x,a.y,b.x,b.y,LINE_WIDTH,color,width,height);
    }

    private static double depth(Vec3 point,Vec3 cameraPos,Vector3f forward) {
        return (point.x-cameraPos.x)*forward.x+(point.y-cameraPos.y)*forward.y+(point.z-cameraPos.z)*forward.z;
    }

    private static ScreenPoint project(GameRenderer renderer, Vec3 cameraPos, Vector3f forward,
                                       double worldX, double worldY, double worldZ, int width, int height) {
        var point=new Vec3(worldX,worldY,worldZ);
        if(depth(point,cameraPos,forward)<=NEAR_DEPTH) return null;
        return toScreen(renderer.projectPointToScreen(point),width,height);
    }

    private static ScreenPoint toScreen(Vec3 ndc,int width,int height) {
        if (!Double.isFinite(ndc.x) || !Double.isFinite(ndc.y)) return null;
        return new ScreenPoint((float)((ndc.x*.5+.5)*width),(float)((.5-ndc.y*.5)*height));
    }

    private static void drawClippedLine(GuiGraphicsExtractor graphics, float x1, float y1, float x2, float y2,
                                        float thickness, int color, int width, int height) {
        float[] clipped = VaultGeometry.clip(x1, y1, x2, y2, 0.0F, 0.0F, width - 1.0F, height - 1.0F);
        if (clipped == null) return;
        float dx = clipped[2] - clipped[0];
        float dy = clipped[3] - clipped[1];
        float length = (float) Math.sqrt(dx * dx + dy * dy);
        if (length < 0.5F) return;
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(clipped[0], clipped[1]);
        pose.rotate((float) Math.atan2(dy, dx));
        int half = Math.max(1, Math.round(thickness * 0.5F));
        graphics.fill(0, -half, Math.max(1, (int) Math.ceil(length)), half, color);
        pose.popMatrix();
    }

    private static boolean shouldRenderTracer(Minecraft client, VaultOptions config) {
        if (!config.renderTracers) return false;
        if (!config.tracerRequiresItem) return true;
        if (cachedIds!=config.tracerItems) {
            cachedIds=config.tracerItems;
            cachedItems=cachedIds.stream().map(Identifier::tryParse).filter(java.util.Objects::nonNull)
                .filter(BuiltInRegistries.ITEM::containsKey).map(BuiltInRegistries.ITEM::getValue)
                .filter(java.util.Objects::nonNull).toList();
        }
        return cachedItems.contains(client.player.getMainHandItem().getItem())
            || cachedItems.contains(client.player.getOffhandItem().getItem());
    }

    private static boolean isVault(BlockState state) {
        return state.getBlock() instanceof VaultBlock;
    }

    static boolean isOminous(BlockState state) {
        return state.hasProperty(VaultBlock.OMINOUS) && Boolean.TRUE.equals(state.getValue(VaultBlock.OMINOUS));
    }

    private static String serverKey(Minecraft client) {
        if (client == null) return "unknown";
        var local=client.getSingleplayerServer();
        if(local!=null) return VaultKey.localWorld(local.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT));
        ServerData info = client.getCurrentServer();
        if (info != null && info.ip != null && !info.ip.isBlank()) return info.ip;
        return "unknown";
    }

    private static String dimensionKey(Level world) {
        if (world == null) return "unknown";
        return world.dimension().identifier().toString();
    }

    private record ScreenPoint(float x, float y) {}
}
