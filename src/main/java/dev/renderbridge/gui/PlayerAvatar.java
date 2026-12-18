package dev.renderbridge.gui;

import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.render.nanovg.Renderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.util.Identifier;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

/**
 * The player's own head, for the profile card.
 *
 * <p>The profile card shows a real head, so this samples the 8x8 face (with the hat/hair
 * layer blended over it) straight out of the skin texture the client already has in memory
 * and uploads those pixels to NanoVG. Nothing is downloaded a second time, no file is
 * written, and the pixels are re-sampled only when the skin actually changes.
 *
 * <p>Every step is guarded: if the skin is not in a readable form (a mod swapping the
 * texture class, a future API change, no player yet) {@link #image()} returns {@code -1}
 * and the caller keeps drawing its bundled avatar instead of an empty box.
 */
public final class PlayerAvatar {
    /** The face occupies one 8x8 cell at (8,8); the hat layer mirrors it at (40,8). */
    private static final int FACE = 8;
    private static final int OFF_X = 8;
    private static final int OFF_Y = 8;
    private static final int HAT_X = 40;
    private static final int HAT_Y = 8;
    /** NanoVG NVG_IMAGE_NEAREST - keeps the pixel art crisp when scaled up. */
    private static final int FLAG_NEAREST = 1 << 5;

    private static int imageId = -1;
    /** The NanoVG context {@link #imageId} was uploaded to; ids do not survive a rebuild. */
    private static long imageContext;
    private static Identifier cachedSkin;

    private PlayerAvatar() {
    }

    /**
     * Image id of the current head, or {@code -1} when it cannot be built right now (the
     * caller then draws its bundled fallback asset).
     */
    public static int image() {
        MinecraftClient mc = DynamicLightingEngine.mc;
        if (mc == null || mc.player == null) return -1;
        try {
            if (imageId > 0 && imageContext != dev.renderbridge.render.nanovg.Context.getHandle()) {
                invalidate();
            }
            Identifier skin = skinTexture(mc);
            if (skin == null) return -1;
            if (imageId > 0 && skin.equals(cachedSkin)) return imageId;

            NativeImage source = pixels(mc, skin);
            if (source == null) return -1;
            if (imageId <= 0) {
                imageId = upload(source);
            } else {
                update(source);
            }
            if (imageId > 0) {
                cachedSkin = skin;
                imageContext = dev.renderbridge.render.nanovg.Context.getHandle();
            }
            return imageId;
        } catch (Throwable t) {
            return -1;
        }
    }

    /** Drops the cached upload, e.g. after the head geometry changed or a resource reload. */
    public static void invalidate() {
        imageId = -1;
        cachedSkin = null;
        imageContext = 0L;
    }

    private static Identifier skinTexture(MinecraftClient mc) {
        if (!(mc.player instanceof AbstractClientPlayerEntity player)) return null;
        SkinTextures textures = player.getSkin();
        if (textures == null || textures.body() == null) return null;
        return textures.body().texturePath();
    }

    /** The skin pixels, when the texture manager happens to hold them as a raw image. */
    private static NativeImage pixels(MinecraftClient mc, Identifier skin) {
        AbstractTexture texture = mc.getTextureManager().getTexture(skin);
        if (texture instanceof NativeImageBackedTexture backed) {
            NativeImage image = backed.getImage();
            if (image != null && image.getWidth() >= 16 && image.getHeight() >= 16) return image;
        }
        return null;
    }

    /**
     * Copies the face (and the hat layer over it) into a tightly packed RGBA buffer that
     * NanoVG can upload.
     */
    private static ByteBuffer face(NativeImage image) {
        boolean hasHat = image.getWidth() >= HAT_X + FACE && image.getHeight() >= HAT_Y + FACE;
        boolean hasFace = image.getWidth() >= OFF_X + FACE && image.getHeight() >= OFF_Y + FACE;
        if (!hasFace && !hasHat) return null;

        ByteBuffer buffer = MemoryUtil.memAlloc(FACE * FACE * 4);
        for (int y = 0; y < FACE; y++) {
            for (int x = 0; x < FACE; x++) {
                int red = 0;
                int green = 0;
                int blue = 0;
                int alpha = 0;

                if (hasHat) {
                    int hat = image.getColorArgb(HAT_X + x, HAT_Y + y);
                    int hatAlpha = hat >>> 24 & 0xFF;
                    if (hatAlpha > 0) {
                        red = hat >>> 16 & 0xFF;
                        green = hat >>> 8 & 0xFF;
                        blue = hat & 0xFF;
                        alpha = hatAlpha;
                    }
                }

                if (hasFace) {
                    int skin = image.getColorArgb(OFF_X + x, OFF_Y + y);
                    int skinAlpha = skin >>> 24 & 0xFF;
                    if (skinAlpha > 0) {
                        int outAlpha = skinAlpha + alpha * (255 - skinAlpha) / 255;
                        if (outAlpha > 0) {
                            red = ((skin >>> 16 & 0xFF) * skinAlpha
                                + red * alpha * (255 - skinAlpha) / 255) / outAlpha;
                            green = ((skin >>> 8 & 0xFF) * skinAlpha
                                + green * alpha * (255 - skinAlpha) / 255) / outAlpha;
                            blue = ((skin & 0xFF) * skinAlpha
                                + blue * alpha * (255 - skinAlpha) / 255) / outAlpha;
                            alpha = outAlpha;
                        }
                    }
                }

                buffer.put((byte) red).put((byte) green).put((byte) blue).put((byte) alpha);
            }
        }
        buffer.flip();
        return buffer;
    }

    private static int upload(NativeImage source) {
        ByteBuffer buffer = null;
        try {
            buffer = face(source);
            if (buffer == null) return -1;
            return Renderer.createImageRGBA(FACE, FACE, buffer, FLAG_NEAREST);
        } catch (Throwable t) {
            return -1;
        } finally {
            if (buffer != null) MemoryUtil.memFree(buffer);
        }
    }

    private static void update(NativeImage source) {
        ByteBuffer buffer = null;
        try {
            buffer = face(source);
            if (buffer == null) return;
            Renderer.updateImageRGBA(imageId, FACE, FACE, buffer, FLAG_NEAREST);
        } catch (Throwable ignored) {
            imageId = -1;
        } finally {
            if (buffer != null) MemoryUtil.memFree(buffer);
        }
    }
}
