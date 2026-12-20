package dev.momohub.camera.mixin;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import dev.momohub.camera.render.ChunkDirtyTracker;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tracks soul camera chunk movement in MC 26.1 via {@link LevelRenderer#renderLevel}.
 */
@Mixin(LevelRenderer.class)
public abstract class MixinLevelRenderer261 {

    @Shadow
    public abstract void setBlocksDirty(int minX, int minY, int maxX, int maxY, int minZ, int maxZ);

    @Unique
    private final ChunkDirtyTracker momohub_camera$chunkTracker = new ChunkDirtyTracker();

    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void momohub_camera$trackCameraChunk(
            GraphicsResourceAllocator allocator,
            DeltaTracker deltaTracker,
            boolean renderBlockOutline,
            CameraRenderState cameraRenderState,
            Matrix4fc frustumMatrix,
            GpuBufferSlice fogBuffer,
            Vector4f fogColor,
            boolean renderSky,
            ChunkSectionsToRender chunkSections,
            CallbackInfo ci
    ) {
        this.momohub_camera$chunkTracker.update(this::setBlocksDirty);
    }
}
