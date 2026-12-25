package com.wynnbridge;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import org.junit.jupiter.api.Test;

class ChatBridgePillTest {
	@Test
	void buildsTheEdenStyleNativeShieldPrefix() {
		assertArrayEquals(new int[] {0xCFFFC, 0xE006, 0xCFFFF, 0xE002, 0xCFFFE},
				ChatBridgeHooks.prefixShieldGlyphs().codePoints().toArray());
	}

	@Test
	void buildsPillFontGlyphsForTheThreeChatBadges() {
		assertGlyphs("BRIDGE", 0xE060, 0xCFFFF, 0xE031, 0xCFFFF, 0xE041, 0xCFFFF,
				0xE038, 0xCFFFF, 0xE033, 0xCFFFF, 0xE036, 0xCFFFF, 0xE034, 0xCFFFF, 0xE062);
		assertGlyphs("MAIL", 0xE060, 0xCFFFF, 0xE03C, 0xCFFFF, 0xE030, 0xCFFFF,
				0xE038, 0xCFFFF, 0xE03B, 0xCFFFF, 0xE062);
		assertGlyphs("SYSTEM", 0xE060, 0xCFFFF, 0xE042, 0xCFFFF, 0xE048, 0xCFFFF,
				0xE042, 0xCFFFF, 0xE043, 0xCFFFF, 0xE034, 0xCFFFF, 0xE03C, 0xCFFFF, 0xE062);
	}

	private static void assertGlyphs(String label, int... expected) {
		assertArrayEquals(expected, ChatBridgeHooks.pillLabel(label).codePoints().toArray());
	}
}
