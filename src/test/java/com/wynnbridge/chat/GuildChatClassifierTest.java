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
	void recognizesShoutFramesAndRejectsLookalikes() {
		String shout = FRAME + "\uE015" + "Wenweia shouts: hello there";
		String guildLine = FRAME + ICON + " " + BADGE + " " + "Alice: shouts: hello there";
		String plainLine = "Wenweia shouts: hello there";

		assertTrue(GuildChatClassifier.isShout(shout));
		assertEquals("Wenweia shouts: hello there", GuildChatClassifier.stripGlyphs(shout));
		assertFalse(GuildChatClassifier.isShout(guildLine));
		assertFalse(GuildChatClassifier.isShout(plainLine));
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

	@Test
	void recognizesGuildSystemLinesWithoutBadge() {
		String join = FRAME + ICON + " BaobahnSith has joined the guild, say hello!";
		String invite = FRAME + ICON + " hunter cat vivy has invited BaobahnSith to the guild";
		String rank = FRAME + ICON + " Legend_36 has set BaobahnSith guild rank from Recruit to Recruiter";

		assertTrue(GuildChatClassifier.isGuildSystem(join));
		assertTrue(GuildChatClassifier.isGuildSystem(invite));
		assertTrue(GuildChatClassifier.isGuildSystem(rank));
	}

	@Test
	void rejectsPartyChatEvenWhenItMentionsTheGuild() {
		String party = FRAME + ICON + " Alice: our guild is cool";

		assertFalse(GuildChatClassifier.isGuildSystem(party));
	}

	@Test
	void rejectsSystemLinesThatDoNotMentionTheGuild() {
		assertFalse(GuildChatClassifier.isGuildSystem(FRAME + ICON + " someone did something"));
	}

	@Test
	void rejectsGuildSystemLinesWithoutTheFrame() {
		assertFalse(GuildChatClassifier.isGuildSystem("BaobahnSith has joined the guild, say hello!"));
	}
}
