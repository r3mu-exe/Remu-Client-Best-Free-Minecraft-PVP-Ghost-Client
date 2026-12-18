package dev.renderbridge.feature.world;

import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.util.ProtectedText;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;

public final class ReleaseEventHandler extends Feature implements TickListener {
	private static final int RELEASE_TICKS = 2;

	private final BooleanSettingEntry showMessage = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x7F,0x63,0x72,0x22,0x76,0x55,0x5A,0x55,0x3E,0x33,0x28}), true);

	private boolean wasEating;
	private int releaseTicksLeft;

	private boolean consumingFood;
	private int startCount = -1;
	private Hand eatingHand = Hand.MAIN_HAND;

	public ReleaseEventHandler() {
		super(ProtectedText.fromInts(new int[]{0x59,0x76,0x7C,0x75,0x6E,0x5E,0x10,0x7B,0x43,0x33,0x31,0x2C,0x39,0x26,0x0A}),
				ProtectedText.fromInts(new int[]{0x5F,0x62,0x78,0x6A,0x6F,0x5A,0x44,0x40,0x45,0x3E,0x38,0x21,0x33,0x63,0x0A,0x14,0x02,0x02,0xFD,0xE6,0xF7,0xF8,0xA0,0xCC,0xC5,0xCA,0x84,0xB6,0xBF,0xAA,0xE8,0xB6,0x96,0x92,0x82,0xC5,0x85,0x7A,0x60,0x79,0x6A,0x5A,0x14,0x4B,0x43,0x4D,0x31,0x22,0x26,0x22,0x0F}),
				-1,
				FeatureCategory.WORLD);
		addSettings(showMessage);
	}

	@Override
	public void onEnable() {
		eventBus.add(TickListener.class, this);
		wasEating = false;
		releaseTicksLeft = 0;
		consumingFood = false;
		startCount = -1;
		eatingHand = Hand.MAIN_HAND;
		super.onEnable();
	}

	@Override
	public void onDisable() {
		eventBus.remove(TickListener.class, this);
		super.onDisable();
	}

	@Override
	public void onTick() {
		if (mc.player == null) return;

		if (releaseTicksLeft > 0) {
			releaseTicksLeft--;
			mc.options.useKey.setPressed(false);
			return;
		}

		boolean isApple = mc.player.isUsingItem()
				&& mc.player.getActiveItem().isOf(Items.GOLDEN_APPLE);

		if (wasEating && !isApple) {
			onAppleFinished();
			return;
		}

		if (isApple) {
			checkStackCount();
			return;
		}

		wasEating = false;
		consumingFood = false;
		startCount = -1;
	}

	private void checkStackCount() {
		ItemStack stack = mc.player.getActiveItem();

		if (!consumingFood) {
			consumingFood = true;
			startCount = stack.getCount();
			eatingHand = ItemStack.areItemsAndComponentsEqual(mc.player.getMainHandStack(), stack)
					? Hand.MAIN_HAND
					: Hand.OFF_HAND;
			wasEating = true;
			return;
		}

		int currentCount = mc.player.getStackInHand(eatingHand).getCount();
		if (startCount != -1 && currentCount < startCount) {
			onAppleFinished();
		}
	}

	private void onAppleFinished() {
		releaseTicksLeft = RELEASE_TICKS;
		mc.options.useKey.setPressed(false);

		if (showMessage.getValue()) {
			mc.player.sendMessage(Text.literal("§aReleased"), true);
		}

		wasEating = false;
		consumingFood = false;
		startCount = -1;
	}
}
