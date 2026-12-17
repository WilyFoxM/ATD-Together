package com.diskree.achievetodo.together;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * The single color palette and message style of the mod.
 * Every player- or admin-facing text goes through here, so the look stays consistent.
 */
public final class Palette {
	/** Warm fox orange: brand accent, team names. */
	public static final int ACCENT = 0xF2A33A;
	/** Main text. */
	public static final int TEXT = 0xE8E2D6;
	/** Secondary text, hints. */
	public static final int MUTED = 0x8F8A82;
	public static final int SUCCESS = 0x8BD17C;
	public static final int ERROR = 0xF06A5F;

	private static final String MARK = "в—† ";

	private Palette() {
	}

	public static MutableComponent text(String text) {
		return Component.literal(text).withColor(TEXT);
	}

	public static MutableComponent muted(String text) {
		return Component.literal(text).withColor(MUTED);
	}

	public static MutableComponent accent(String text) {
		return Component.literal(text).withColor(ACCENT);
	}

	/** {@code [Foxes]} in the accent color. */
	public static MutableComponent teamTag(String teamName) {
		return Component.literal("[" + teamName + "]").withColor(ACCENT);
	}

	public static MutableComponent ok(Component body) {
		return Component.literal(MARK).withColor(SUCCESS).append(body);
	}

	public static MutableComponent error(Component body) {
		return Component.literal(MARK).withColor(ERROR).append(body);
	}

	public static MutableComponent info(Component body) {
		return Component.literal(MARK).withColor(ACCENT).append(body);
	}
}
