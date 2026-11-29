package com.wynnbridge.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ImageLinksTest {
	@Test
	void acceptsDirectHttpsImagesOnTrustedCdns() {
		assertTrue(ImageLinks.isPreviewable("https://cdn.discordapp.com/attachments/1/2/pic.png?ex=abc"));
		assertTrue(ImageLinks.isPreviewable("https://media.discordapp.net/attachments/1/2/pic.JPG"));
		assertTrue(ImageLinks.isPreviewable("https://images-ext-1.discordapp.net/external/x/pic.png"));
		assertTrue(ImageLinks.isPreviewable("https://cdn.discordapp.com/attachments/1/2/pic.webp"));
		assertTrue(ImageLinks.isPreviewable("https://i.imgur.com/abc.gif"));
		assertTrue(ImageLinks.isPreviewable("https://media.tenor.com/abc.gif"));
		assertTrue(ImageLinks.isPreviewable("https://media1.giphy.com/media/abc/ghi.png"));
		assertTrue(ImageLinks.isPreviewable("https://static.klipy.com/abc.gif"));
		assertTrue(ImageLinks.isPreviewable("https://cdn.wynncraft.com/abc.jpg"));
	}

	@Test
	void rejectsUntrustedNonHttpsOrNonImageLinks() {
		assertFalse(ImageLinks.isPreviewable("https://example.com/a.png"));
		assertFalse(ImageLinks.isPreviewable("http://cdn.discordapp.com/a.png"));
		assertFalse(ImageLinks.isPreviewable("https://cdn.discordapp.com/a.txt"));
		assertFalse(ImageLinks.isPreviewable("https://cdn.discordapp.com/a"));
		assertFalse(ImageLinks.isPreviewable("https://cdn.discordapp.com:8443/a.png"));
		assertFalse(ImageLinks.isPreviewable("https://cdn.discordapp.com.evil.example/a.png"));
		assertFalse(ImageLinks.isPreviewable("not a url"));
		assertFalse(ImageLinks.isPreviewable(null));
	}

	@Test
	void labelsGifsSeparatelyFromStillImages() {
		assertTrue(ImageLinks.isGif("https://cdn.discordapp.com/a.GIF?x=1"));
		assertFalse(ImageLinks.isGif("https://cdn.discordapp.com/a.png"));
		assertEquals("[GIF]", ImageLinks.label("https://cdn.discordapp.com/a.gif"));
		assertEquals("[Image]", ImageLinks.label("https://cdn.discordapp.com/a.png"));
	}
}
