package dev.momohub.camera.render;

import dev.momohub.camera.camera.CameraState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * Marks newly entered chunk columns dirty when the soul camera moves between chunks.
 */
public final class ChunkDirtyTracker {
    private int lastCameraChunkX = Integer.MIN_VALUE;
    private int lastCameraChunkZ = Integer.MIN_VALUE;

    @FunctionalInterface
    public interface DirtyMarker {
        void setBlocksDirty(int minX, int minY, int maxX, int maxY, int minZ, int maxZ);
    }

    public void update(DirtyMarker marker) {
        if (!CameraState.isActive()) {
            return;
        }
        LocalPlayer cam = CameraState.getCamera();
        if (cam == null) {
            return;
        }

        int chunkX = cam.getBlockX() >> 4;
        int chunkZ = cam.getBlockZ() >> 4;
        if (this.lastCameraChunkX == Integer.MIN_VALUE) {
            this.lastCameraChunkX = chunkX;
            this.lastCameraChunkZ = chunkZ;
            return;
        }
        if (chunkX != this.lastCameraChunkX || chunkZ != this.lastCameraChunkZ) {
            int viewDistance = Minecraft.getInstance().options.renderDistance().get();
            for (int cx = chunkX - viewDistance; cx <= chunkX + viewDistance; cx++) {
                for (int cz = chunkZ - viewDistance; cz <= chunkZ + viewDistance; cz++) {
                    boolean newColumn = Math.abs(cx - this.lastCameraChunkX) > viewDistance
                            || Math.abs(cz - this.lastCameraChunkZ) > viewDistance;
                    if (newColumn) {
                        marker.setBlocksDirty(cx << 4, -64, cz << 4, (cx << 4) + 15, 320, (cz << 4) + 15);
                    }
                }
            }
            this.lastCameraChunkX = chunkX;
            this.lastCameraChunkZ = chunkZ;
        }
    }
}
