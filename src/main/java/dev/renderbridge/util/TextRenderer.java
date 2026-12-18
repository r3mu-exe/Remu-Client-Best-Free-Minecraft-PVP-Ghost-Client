package dev.renderbridge.util;

import org.joml.Matrix4f;
import org.joml.Matrix3x2fStack;
import dev.renderbridge.font.FontManager;
import dev.renderbridge.feature.client.GlowOverlayFeature;
import net.minecraft.client.gui.DrawContext;

import static dev.renderbridge.engine.DynamicLightingEngine.mc;

public final class TextRenderer {

	private static Matrix4f convert3x2to4x4(Matrix3x2fStack m) {
		return new Matrix4f(
			m.m00(), m.m01(), 0.0f, 0.0f,
			m.m10(), m.m11(), 0.0f, 0.0f,
			0.0f,    0.0f,    1.0f, 0.0f,
			m.m20(), m.m21(), 0.0f, 1.0f
		);
	}

	public static Matrix4f buildProjection(DrawContext context) {
		float w = (float) mc.getWindow().getScaledWidth();
		float h = (float) mc.getWindow().getScaledHeight();
		Matrix4f ortho = new Matrix4f().ortho(0, w, h, 0, -1000, 1000);
		return ortho.mul(convert3x2to4x4(context.getMatrices()));
	}

	public static void drawMsdfString(CharSequence string, DrawContext context, float x, float y, float size, int color) {
		if (dev.renderbridge.util.render.msdf.Msdf.hasFonts() && FontManager.QUICKSAND != null) {
			Matrix4f combined = buildProjection(context);
			dev.renderbridge.util.render.pipeline.MsdfPipeline.drawString(
				combined, FontManager.QUICKSAND, string, x, y, size, color, 0f, 0f
			);
		}
	}

	public static void drawMsdfIcon(CharSequence icon, DrawContext context, float x, float y, float size, int color) {
		if (dev.renderbridge.util.render.msdf.Msdf.hasFonts() && FontManager.ICONS_SPARK != null) {
			Matrix4f combined = buildProjection(context);
			dev.renderbridge.util.render.pipeline.MsdfPipeline.drawString(
				combined, FontManager.ICONS_SPARK, icon, x, y, size, color, 0f, 0f
			);
		}
	}

	// -------------------------------------------------------------------------
	// Public API
	// -------------------------------------------------------------------------

	public static void drawString(CharSequence string, DrawContext context, int x, int y, int color) {
		drawString(string, context, (float) x, (float) y, color);
	}

	public static void drawString(CharSequence string, DrawContext context, float x, float y, int color) {
		if (GlowOverlayFeature.customFont.getValue()) {
			drawMsdfString(string, context, x, y, 9f, color);
		} else {
			drawMinecraftText(string, context, (int) x, (int) y, color);
		}
	}

	public static void drawCenteredString(CharSequence string, DrawContext context, int x, int y, int color) {
		drawCenteredString(string, context, (float) x, (float) y, color);
	}

	public static void drawCenteredString(CharSequence string, DrawContext context, float x, float y, int color) {
		if (GlowOverlayFeature.customFont.getValue()) {
			float w = getWidth(string);
			drawMsdfString(string, context, x - w / 2f, y, 9f, color);
		} else {
			drawCenteredMinecraftText(string, context, (int) x, (int) y, color);
		}
	}

	public static void drawLargeString(CharSequence string, DrawContext context, int x, int y, int color) {
		if (GlowOverlayFeature.customFont.getValue()) {
			drawMsdfString(string, context, x, y, 12f, color);
		} else {
			drawLargerMinecraftText(string, context, x, y, color);
		}
	}

	public static int getWidth(CharSequence string) {
		if (GlowOverlayFeature.customFont.getValue()
				&& dev.renderbridge.util.render.msdf.Msdf.hasFonts()
				&& FontManager.QUICKSAND != null) {
			return (int) FontManager.QUICKSAND.getStringWidth(string, 9f);
		}
		return mc.textRenderer.getWidth(string.toString()) * 2;
	}

	public static int getLargeWidth(CharSequence string) {
		if (GlowOverlayFeature.customFont.getValue()
				&& dev.renderbridge.util.render.msdf.Msdf.hasFonts()
				&& FontManager.QUICKSAND != null) {
			return (int) FontManager.QUICKSAND.getStringWidth(string, 12f);
		}
		return mc.textRenderer.getWidth(string.toString()) * 3;
	}

	// -------------------------------------------------------------------------
	// Vanilla Minecraft text helpers
	// -------------------------------------------------------------------------

	public static void drawMinecraftText(CharSequence string, DrawContext context, int x, int y, int color) {
		Matrix3x2fStack matrices = context.getMatrices();
		matrices.pushMatrix();
		matrices.scale(2f, 2f);
		context.drawText(mc.textRenderer, string.toString(), x / 2, y / 2, color, false);
		matrices.popMatrix();
	}

	public static void drawLargerMinecraftText(CharSequence string, DrawContext context, int x, int y, int color) {
		Matrix3x2fStack matrices = context.getMatrices();
		matrices.pushMatrix();
		matrices.scale(3f, 3f);
		context.drawText(mc.textRenderer, string.toString(), x / 3, y / 3, color, false);
		matrices.popMatrix();
	}

	public static void drawCenteredMinecraftText(CharSequence string, DrawContext context, int x, int y, int color) {
		Matrix3x2fStack matrices = context.getMatrices();
		matrices.pushMatrix();
		matrices.scale(2f, 2f);
		context.drawText(mc.textRenderer, string.toString(),
			(x / 2) - (mc.textRenderer.getWidth(string.toString()) / 2), y / 2, color, false);
		matrices.popMatrix();
	}
}
