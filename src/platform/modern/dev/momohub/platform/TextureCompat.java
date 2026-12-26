package dev.momohub.platform;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.texture.DynamicTexture;
import java.awt.Rectangle;
import java.nio.ByteBuffer;

public final class TextureCompat {
    private TextureCompat() {}

    public static void upload(DynamicTexture target,ByteBuffer pixels,Rectangle region) {
        RenderSystem.getDevice().createCommandEncoder().writeToTexture(target.getTexture(),pixels,
            0,0,region.x,region.y,region.width,region.height);
    }
}
