package net.okkara.logicraft.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.HashMap;
import java.util.Map;

/** The colour a Fluid Capsule's fluid layer is drawn in. */
final class CapsuleColors {

    private static final Map<ResourceLocation, Integer> AVERAGES = new HashMap<>();

    /**
     * The fluid's own tint, or — for fluids like lava whose tint is plain white because the colour is baked
     * into their texture — the average colour of that texture.
     */
    static int of(FluidStack fluid) {
        IClientFluidTypeExtensions extensions = IClientFluidTypeExtensions.of(fluid.getFluid());
        int tint = extensions.getTintColor(fluid);
        if ((tint & 0xFFFFFF) != 0xFFFFFF) {
            return tint | 0xFF000000;
        }
        ResourceLocation still = extensions.getStillTexture(fluid);
        return still == null ? 0xFFFFFFFF : AVERAGES.computeIfAbsent(still, CapsuleColors::average);
    }

    private static int average(ResourceLocation texture) {
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(texture);
        NativeImage image = sprite.contents().getOriginalImage();
        long r = 0, g = 0, b = 0;
        int count = 0;
        for (int y = 0; y < sprite.contents().height(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int abgr = image.getPixelRGBA(x, y);
                if ((abgr >>> 24) == 0) {
                    continue;
                }
                r += abgr & 0xFF;
                g += (abgr >> 8) & 0xFF;
                b += (abgr >> 16) & 0xFF;
                count++;
            }
        }
        if (count == 0) {
            return 0xFFFFFFFF;
        }
        return 0xFF000000 | ((int) (r / count) << 16) | ((int) (g / count) << 8) | (int) (b / count);
    }

    private CapsuleColors() {
    }
}
