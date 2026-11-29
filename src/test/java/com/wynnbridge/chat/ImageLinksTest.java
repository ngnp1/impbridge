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
		assertTrue(ImageLinks.isPreviewable("https://static.klipy.com/ii/hash/0e/fc/anim.webp"));
		assertTrue(ImageLinks.isPreviewable("https://cdn.discordapp.com/attachments/1/2/anim.gif?ex=abc&is=def&hm=ghi"));
		assertTrue(ImageLinks.isPreviewable("https://cdn.wynncraft.com/abc.jpg"));
	}

	@Test
	void identifiesKlipyMediaAndItsSourcePage() {
		assertTrue(ImageLinks.isKlipyImage(
				"https://static.klipy.com/ii/2f34308bfc69e8c858753b83566e3ab4/0e/fc/8qRHrBtSS047A.webp"));
		assertTrue(ImageLinks.isKlipyPage("https://klipy.com/sites/boing-cat"));
		assertFalse(ImageLinks.isPreviewable("https://klipy.com/sites/boing-cat"));
		assertFalse(ImageLinks.isKlipyImage("https://static.klipy.com/abc.txt"));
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
