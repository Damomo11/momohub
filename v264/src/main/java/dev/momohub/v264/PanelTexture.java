package dev.momohub.v264;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;

/** The screen owns this texture and blits its view directly in 26.4. */
public final class PanelTexture implements AutoCloseable {
    private final NativeImage pixels;
    private final GpuTexture texture;
    private final GpuTextureView view;

    public PanelTexture(String label, int width, int height, boolean clear) {
        var device = RenderSystem.getDevice();
        pixels = new NativeImage(width, height, clear);
        try {
            texture = device.createTexture(label, GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                GpuFormat.RGBA8_UNORM, width, height, 1, 1);
            try {
                view = device.createTextureView(texture);
            } catch (Throwable failure) {
                texture.close();
                throw failure;
            }
        } catch (Throwable failure) {
            pixels.close();
            throw failure;
        }
    }

    public NativeImage getPixels() { return pixels; }
    public GpuTexture getTexture() { return texture; }
    public GpuTextureView getTextureView() { return view; }

    public void upload() {
        RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, pixels.getPixelBytes(),
            0, 0, 0, 0, pixels.getWidth(), pixels.getHeight());
    }

    @Override public void close() {
        view.close();
        texture.close();
        pixels.close();
    }
}
