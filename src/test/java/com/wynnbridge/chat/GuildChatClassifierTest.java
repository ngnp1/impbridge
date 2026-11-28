package com.wynnbridge.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class GuildChatClassifierTest {
	private static final String FRAME = new String(Character.toChars(0xCFFFC));
	private static final String ICON = new String(Character.toChars(0xE001));
	private static final String BADGE = new String(Character.toChars(0xE000));
	private static final String WHISPER_ARROW = new String(Character.toChars(0xE002));

	@Test
	void recognizesGuildLinesAcrossChangingGlyphs() {
		String raw = FRAME + ICON + " " + BADGE + " " + "Chief Alice: hello";

		assertTrue(GuildChatClassifier.isGuildChat(raw));
	}

	@Test
	void rejectsPartyAndWhisperLines() {
		String party = FRAME + ICON + " Alice: hello";
		String whisper = FRAME + ICON + " " + BADGE + " Alice " + WHISPER_ARROW + " Bob: hello";

		assertFalse(GuildChatClassifier.isGuildChat(party));
		assertFalse(GuildChatClassifier.isGuildChat(whisper));
	}

	@Test
	void rejectsLinesWithoutTheWynncraftFrame() {
		assertFalse(GuildChatClassifier.isGuildChat("Alice: hello"));
	}

	@Test
	void stripsFormattingGlyphsAndNormalizesWhitespace() {
		String raw = "§b" + FRAME + "Alice:\nhello" + "\u200B";

		assertEquals("Alice: hello", GuildChatClassifier.stripGlyphs(raw));
	}

	@Test
	void hexPrefixUsesCodePointsAndLimitsOutputToThree() {
		assertEquals("[CFFFC E001 41]", GuildChatClassifier.hexPrefix(FRAME + ICON + "Alice"));
	}
}
