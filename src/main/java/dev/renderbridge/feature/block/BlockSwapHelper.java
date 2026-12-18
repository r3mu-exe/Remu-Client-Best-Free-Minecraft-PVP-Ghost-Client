package dev.renderbridge.feature.block;

import dev.renderbridge.event.events.PacketReceiveListener;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.util.ProtectedText;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;

public final class BlockSwapHelper extends Feature implements PacketReceiveListener, TickListener {
	private static final byte WARD_POP_STATUS = 35;

	/**
	 * How many ticks the module keeps trying after a totem pops. The client's own
	 * inventory lags the server by half a round trip, so on a high ping the apple
	 * (and the emptied offhand) can still be invisible on the pop tick.
	 */
	private static final int RETRY_TICKS = 10;

	/** One tick of pause before a retry, so a retry never fights itself. */
	private static final int RETRY_STEP = 1;

	private final NumberSettingEntry delay = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x5A,0x72,0x60,0x64,0x7B}), 0, 10, 0, 1);
	private final BooleanSettingEntry enchantedFirst = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x5B,0x79,0x6F,0x6D,0x63,0x55,0x44,0x4C,0x42,0x7F,0x12,0x24,0x38,0x30,0x0C}), false);

	private int pendingTicks = -1;
	private int windowTicks;
	private boolean offHandHadTotem;

	public BlockSwapHelper() {
		super(ProtectedText.fromInts(new int[]{0x4E,0x78,0x7C,0x25,0x45,0x5A,0x40,0x59,0x4A,0x3A}), ProtectedText.fromInts(new int[]{0x53,0x78,0x7A,0x60,0x71,0x1B,0x57,0x46,0x4A,0x3B,0x31,0x23,0x6A,0x22,0x08,0x01,0x02,0x02,0xBC,0xE1,0xFD,0xAB,0xEF,0xDF,0xD0,0xC7,0xC5,0xB3,0xBE,0xF3,0xA9,0xA7,0x8A,0x92,0x9E,0xC5,0x96,0x74,0x64,0x6C,0x6B,0x1F,0x44,0x42,0x5A}), -1, FeatureCategory.ATTACK);
		addSettings(delay, enchantedFirst);
	}

	@Override
	public void onEnable() {
		eventBus.add(PacketReceiveListener.class, this);
		eventBus.add(TickListener.class, this);
		reset();
		super.onEnable();
	}

	@Override
	public void onDisable() {
		eventBus.remove(PacketReceiveListener.class, this);
		eventBus.remove(TickListener.class, this);
		reset();
		super.onDisable();
	}

	@Override
	public void onPacketReceive(PacketReceiveEvent event) {
		if (mc.player == null || mc.world == null) return;
		if (event.packet instanceof EntityStatusS2CPacket packet && packet.getStatus() == WARD_POP_STATUS) {
			Entity entity = packet.getEntity(mc.world);
			if (entity == mc.player) {
				arm(false);
			}
		}
	}

	@Override
	public void onTick() {
		if (mc.player == null || mc.world == null || mc.interactionManager == null) return;

		detectOffHandPop();

		if (pendingTicks < 0) return;

		if (windowTicks-- <= 0) {
			reset();
			return;
		}

		// Never click the inventory while a container is open, and never after death —
		// the server drops those clicks and AGC-style checks flag them. The tick is
		// simply skipped; the window above still bounds the wait.
		if (mc.currentScreen != null || mc.player.isDead() || mc.player.isSpectator()) return;

		if (pendingTicks-- > 0) return;

		if (hasAppleInOffHand()) {
			reset();
			return;
		}

		int slot = findAppleSlot();
		if (slot == -1 || !AppleSwapPlan.usable(slot)) {
			// Inventory not synced yet (or no apple at all): try again next tick.
			pendingTicks = RETRY_STEP;
			return;
		}

		swapAppleIntoOffHand(slot);
	}

	/**
	 * Second pop trigger, seen from the inventory instead of the network: the totem
	 * that was in the offhand is gone. Servers that answer a pop with their own
	 * inventory handling (death-protection plugins, custom offhand refills) can keep
	 * the totem-pop entity status away from the popping player, which left the packet
	 * trigger silent on a live server while a local world always delivered it.
	 */
	private void detectOffHandPop() {
		boolean hasTotem = mc.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING);
		boolean popped = offHandHadTotem && !hasTotem;
		offHandHadTotem = hasTotem;
		if (popped) {
			arm(true);
		}
	}

	/** Starts (or refreshes) the window a pop opens. A pop already in flight wins. */
	private void arm(boolean onlyWhenIdle) {
		if (onlyWhenIdle && pendingTicks >= 0) return;
		pendingTicks = delay.getValueInt();
		windowTicks = RETRY_TICKS;
	}

	/**
	 * Moves the apple into the offhand with one vanilla inventory click (see
	 * {@link OffhandSwap}) so the server resolves it as a plain inventory action: the
	 * clicked stack trades places with the offhand, leaving the held item, the selected
	 * hotbar slot and every other slot exactly where they were.
	 */
	private void swapAppleIntoOffHand(int slot) {
		OffhandSwap.swapIntoOffhand(slot);
		// One click per pop: only the apple lookup may be retried.
		pendingTicks = -1;
		windowTicks = 0;
	}

	private void reset() {
		pendingTicks = -1;
		windowTicks = 0;
	}

	private boolean hasAppleInOffHand() {
		return isApple(mc.player.getOffHandStack().getItem());
	}

	private static boolean isApple(Item item) {
		return item == Items.GOLDEN_APPLE || item == Items.ENCHANTED_GOLDEN_APPLE;
	}

	private int findAppleSlot() {
		if (enchantedFirst.getValue()) {
			int enchanted = findItemSlot(Items.ENCHANTED_GOLDEN_APPLE);
			if (enchanted != -1) return enchanted;
		}
		int normal = findItemSlot(Items.GOLDEN_APPLE);
		if (normal != -1) return normal;
		return findItemSlot(Items.ENCHANTED_GOLDEN_APPLE);
	}

	private int findItemSlot(Item item) {
		for (int i = 0; i < 36; i++) {
			ItemStack stack = mc.player.getInventory().getStack(i);
			if (!stack.isEmpty() && stack.isOf(item)) return i;
		}
		return -1;
	}
}
