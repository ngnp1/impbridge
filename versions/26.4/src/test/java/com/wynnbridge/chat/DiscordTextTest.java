package com.wynnbridge.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class DiscordTextTest {
	@Test
	void replacesCustomEmojiWithItsName() {
		assertEquals("hello :party_parrot: there",
				DiscordText.customEmojiAsText("hello <:party_parrot:123456789012345678> there"));
	}

	@Test
	void handlesAnimatedEmoji() {
		assertEquals(":kekw:", DiscordText.customEmojiAsText("<a:kekw:987654321098765432>"));
	}

	@Test
	void replacesEveryEmojiInALine() {
		assertEquals(":one: and :two:",
				DiscordText.customEmojiAsText("<:one:1> and <a:two:2>"));
	}

	@Test
	void leavesNormalTextAndExistingShortcodesAlone() {
		assertEquals("hello :smile: world", DiscordText.customEmojiAsText("hello :smile: world"));
	}

	@Test
	void leavesMalformedMarkupAlone() {
		assertEquals("<:missing-id:> <:has space:1>", DiscordText.customEmojiAsText("<:missing-id:> <:has space:1>"));
	}

	@Test
	void handlesEmptyContent() {
		assertEquals("", DiscordText.customEmojiAsText(null));
		assertEquals("", DiscordText.customEmojiAsText(""));
	}
}
