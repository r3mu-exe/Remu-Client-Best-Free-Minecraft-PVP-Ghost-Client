package dev.renderbridge.compat;

import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;

/**
 * Shared state between the Hitbox / Reach modules and their targeting mixins.
 * Updated every tick by the modules; read by the mixins on every raycast.
 */
public final class SpanCompat {

	// Hitbox module
	public static boolean spanArmed;
	public static float spanWidth;
	public static float spanRange;
	public static boolean spanGate;
	public static boolean spanKinds;

	// Reach module (value = total attack spanLength in blocks, 3.0 = vanilla)
	public static boolean spanReach;
	public static float spanLength;
	public static boolean spanReachGate;

	private SpanCompat() {
	}

	public static boolean spanHeld() {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc == null || mc.player == null) return false;
		ItemStack stack = mc.player.getMainHandStack();
		return stack.isIn(ItemTags.SWORDS)
				|| stack.isIn(ItemTags.AXES)
				|| stack.isOf(Items.MACE)
				|| stack.isOf(Items.TRIDENT)
				|| stack.getItem().toString().toLowerCase().contains("spear");
	}
}
