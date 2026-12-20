package dev.momohub.vault.runtime;

import dev.momohub.Preferences;
import dev.momohub.vault.VaultColors;
import dev.momohub.vault.VaultGeometry;
import dev.momohub.vault.VaultKey;
import dev.momohub.vault.VaultOptions;
import dev.momohub.vault.VaultStorage;
import java.util.HashMap;
import java.util.List;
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
    private static final Identifier OVERLAY_ID = Identifier.fromNamespaceAndPath("momohub", "vault_overlay");

    private static Preferences prefs;
    private static VaultStorage storage;
    private static boolean registered;
    // Fabric supplies block entities as chunks arrive, including distant loaded chunks.
    // Keep just the vaults so changing range or enabling the overlay needs no rescan.
    private static final Map<BlockPos, Tracked> loaded=new HashMap<>();
    private record Tracked(VaultBlockEntity entity,VaultKey key) {}
    private static ClientLevel indexedWorld;
    private static String server,dimension;
    private static int refreshTicks;
    private static List<String> cachedIds;
    private static List<Item> cachedItems=List.of();

    private VaultClient() {}

    public static void configure(Preferences preferences) {
        prefs = preferences;
        storage = new VaultStorage(FabricLoader.getInstance().getConfigDir().resolve("momohub-vaults.json"));
        storage.load();
        worldChanged(null);
        refreshTicks = REFRESH_CHECK_TICKS;
        if (registered) return;
        registered = true;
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

    private static void worldChanged(ClientLevel world) {
        if(indexedWorld==world) return;
        indexedWorld=world;
        loaded.clear();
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
        if(client.level!=null && client.player!=null && --refreshTicks<=0) {
            refreshTicks=REFRESH_CHECK_TICKS;
            storage.applyRefresh(options(),server,dimension,System.currentTimeMillis());
        }
    }

    private static InteractionResult onUseBlock(Player player, Level world, InteractionHand hand, BlockHitResult hit) {
        if (prefs == null || !world.isClientSide() || hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        BlockPos pos = hit.getBlockPos();
        if (!isVault(world.getBlockState(pos))) return InteractionResult.PASS;
        Minecraft client = Minecraft.getInstance();
        VaultKey key = new VaultKey(serverKey(client), dimensionKey(world), pos.getX(), pos.getY(), pos.getZ());
        storage.exclude(key, System.currentTimeMillis());
        return InteractionResult.PASS;
    }

    public static void renderHud(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        Minecraft client = Minecraft.getInstance();
        if (prefs == null || client.player == null || client.level == null || !enabled() || loaded.isEmpty()) return;
        VaultOptions config = options();
        GameRenderer renderer = client.gameRenderer;
        Camera camera = renderer.getMainCamera();
        if (!camera.isInitialized()) return;
        Vec3 cameraPos = camera.position();
        Vector3f forward = new Vector3f(camera.forwardVector());
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        if (width <= 0 || height <= 0) return;

        if(client.level!=indexedWorld) return;
        BlockPos playerPos = client.player.blockPosition();
        long rangeBlocks = VaultOptions.clampRange(config.rangeBlocks);
        boolean renderTracer = shouldRenderTracer(client, config);
        int tracerColor = VaultColors.opaque(config.tracerColor);

        for (Tracked target : loaded.values()) {
            VaultKey key = target.key();
            if (target.entity().isRemoved()) continue;
            if (!VaultGeometry.inRange(key, playerPos.getX(), playerPos.getY(), playerPos.getZ(), rangeBlocks)) continue;
            boolean ominous=isOminous(target.entity().getBlockState());
            if (!config.accepts(ominous)) continue;
            boolean excluded = storage.isExcluded(key);
            if (excluded && config.excludedMode == VaultOptions.ExcludedMode.HIDE) continue;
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
                if(cx>=-2 && cy>=-2 && cx<width+2 && cy<height+2)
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
                if (center != null) {
                    drawClippedLine(graphics, width * 0.5F, height * 0.5F, center.x, center.y,
                        LINE_WIDTH, tracerColor, width, height);
                }
            }
        }
    }

    public static void drawBlockOutlines(GuiGraphicsExtractor graphics,GameRenderer renderer,
                                         Iterable<BlockPos> blocks,int color) {
        Camera camera=renderer.getMainCamera();
        if(!camera.isInitialized()) return;
        Vec3 eye=camera.position();
        Vector3f forward=new Vector3f(camera.forwardVector());
        int width=graphics.guiWidth(), height=graphics.guiHeight();
        for(BlockPos block:blocks) {
            ScreenPoint[] corners=new ScreenPoint[8];
            for(int i=0;i<corners.length;i++) {
                corners[i]=project(renderer,eye,forward,
                    VaultGeometry.cornerX(i,block.getX(),BOX_EXPAND),
                    VaultGeometry.cornerY(i,block.getY(),BOX_EXPAND),
                    VaultGeometry.cornerZ(i,block.getZ(),BOX_EXPAND),width,height);
            }
            for(int[] edge:VaultGeometry.BOX_EDGES) {
                var a=corners[edge[0]];
                var b=corners[edge[1]];
                if(a!=null && b!=null)
                    drawClippedLine(graphics,a.x,a.y,b.x,b.y,LINE_WIDTH,color,width,height);
            }
        }
    }

    private static ScreenPoint project(GameRenderer renderer, Vec3 cameraPos, Vector3f forward,
                                       double worldX, double worldY, double worldZ, int width, int height) {
        double dx = worldX - cameraPos.x;
        double dy = worldY - cameraPos.y;
        double dz = worldZ - cameraPos.z;
        if (dx * forward.x + dy * forward.y + dz * forward.z <= 0.05) return null;
        Vec3 ndc = renderer.projectPointToScreen(new Vec3(worldX, worldY, worldZ));
        if (!Double.isFinite(ndc.x) || !Double.isFinite(ndc.y)) return null;
        float nx = (float) Math.clamp(ndc.x, -32.0, 32.0);
        float ny = (float) Math.clamp(ndc.y, -32.0, 32.0);
        return new ScreenPoint((nx * 0.5F + 0.5F) * width, (0.5F - ny * 0.5F) * height);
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

    private static boolean isOminous(BlockState state) {
        return state.hasProperty(VaultBlock.OMINOUS) && Boolean.TRUE.equals(state.getValue(VaultBlock.OMINOUS));
    }

    private static String serverKey(Minecraft client) {
        if (client == null) return "unknown";
        if (client.hasSingleplayerServer()) return "singleplayer";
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
