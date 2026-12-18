package dev.renderbridge.render.gl;

import net.minecraft.util.Identifier;

/** One tinted atlas image in design-space coordinates. */
public record GlIcon(Identifier texture, float x, float y, float size, int argb) {}
