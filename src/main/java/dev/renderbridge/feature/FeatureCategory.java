package dev.renderbridge.feature;

import dev.renderbridge.util.ProtectedText;

public enum FeatureCategory {
	ATTACK(ProtectedText.fromInts(new int[]{0x5D,0x78,0x61,0x67,0x63,0x4F}), "/assets/renderbridge/icons/sword.png"),
	AUTO(ProtectedText.fromInts(new int[]{0x53,0x76,0x6F,0x77,0x6D}), "/assets/renderbridge/icons/hammer.png"),
	CONTROL(ProtectedText.fromInts(new int[]{0x53,0x78,0x7A,0x60,0x6F,0x5E,0x5E,0x5D}), "/assets/renderbridge/icons/user-round.png"),
	WORLD(ProtectedText.fromInts(new int[]{0x53,0x7E,0x7F,0x66}), "/assets/renderbridge/icons/star.png"),
	VISUAL(ProtectedText.fromInts(new int[]{0x48,0x7E,0x7F,0x70,0x63,0x57,0x43}), "/assets/renderbridge/icons/eye.png"),
	INTERFACE(ProtectedText.fromInts(new int[]{0x5D,0x7B,0x65,0x60,0x6C,0x4F}), "/assets/renderbridge/icons/key-round.png"),
	ARCHIVE(ProtectedText.fromInts(new int[]{0x51,0x7B,0x68,0x25,0x4F,0x54,0x54,0x5C,0x4A,0x3A,0x27}), "/assets/renderbridge/icons/star.png");
	public final CharSequence name;
	public final String icon;

	FeatureCategory(CharSequence name, String icon) {
		this.name = name;
		this.icon = icon;
	}
}

