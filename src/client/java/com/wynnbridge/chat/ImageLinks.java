package com.wynnbridge.chat;

import java.net.URI;
import java.util.Locale;
import java.util.Set;

/**
 * Decides which URLs in relayed Discord text are safe to turn into hover
 * previews. Only HTTPS image links on known CDNs qualify; everything else stays
 * a plain clickable link so a crafted message cannot make every player fetch an
 * arbitrary host.
 */
public final class ImageLinks {
	private static final Set<String> TRUSTED_HOSTS = Set.of(
			// Discord
			"cdn.discordapp.com", "media.discordapp.net",
			// Imgur
			"i.imgur.com",
			// Tenor (Discord GIF picker)
			"media.tenor.com", "media1.tenor.com", "c.tenor.com",
			// Giphy
			"media.giphy.com", "i.giphy.com",
			"media0.giphy.com", "media1.giphy.com", "media2.giphy.com",
			"media3.giphy.com", "media4.giphy.com",
			// Klipy (Discord GIF picker)
			"static.klipy.com", "static1.klipy.com", "static2.klipy.com",
			// Wynncraft
			"cdn.wynncraft.com");

	private ImageLinks() {
	}

	/** True for a direct HTTPS PNG/JPEG/GIF/WebP/BMP link on a trusted CDN. */
	public static boolean isPreviewable(String url) {
		URI uri = parse(url);
		if (uri == null || !"https".equalsIgnoreCase(uri.getScheme())) {
			return false;
		}
		if (uri.getPort() != -1 && uri.getPort() != 443) {
			return false;
		}
		if (!isTrustedHost(uri.getHost())) {
			return false;
		}
		return isImagePath(uri.getPath());
	}

	/** True when a previewable URL points at a GIF. */
	public static boolean isGif(String url) {
		URI uri = parse(url);
		return uri != null && isImagePath(uri.getPath()) && lower(uri.getPath()).endsWith(".gif");
	}

	/** True for a direct image URL on Klipy's static media CDN. */
	public static boolean isKlipyImage(String url) {
		URI uri = parse(url);
		if (uri == null || !isPreviewable(url) || uri.getHost() == null) {
			return false;
		}
		String host = lower(uri.getHost());
		return host.matches("static\\d*\\.klipy\\.com");
	}

	/** True for a Klipy page URL that may accompany a direct CDN image. */
	public static boolean isKlipyPage(String url) {
		URI uri = parse(url);
		if (uri == null || uri.getHost() == null || uri.getPath() == null) {
			return false;
		}
		String host = lower(uri.getHost());
		return (host.equals("klipy.com") || host.equals("www.klipy.com"))
				&& uri.getPath().startsWith("/sites/");
	}

	/** The in-chat label for a previewable URL. */
	public static String label(String url) {
		return isGif(url) ? "[GIF]" : "[Image]";
	}

	private static URI parse(String url) {
		if (url == null || url.isBlank()) {
			return null;
		}
		try {
			return URI.create(url.trim());
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	private static boolean isTrustedHost(String rawHost) {
		if (rawHost == null) {
			return false;
		}
		String host = lower(rawHost);
		if (TRUSTED_HOSTS.contains(host)) {
			return true;
		}
		// Discord and Klipy use numbered CDN subdomains (images-ext-1, static3, ...).
		return host.endsWith(".discordapp.com")
				|| host.endsWith(".discordapp.net")
				|| host.endsWith(".klipy.com");
	}

	private static boolean isImagePath(String rawPath) {
		if (rawPath == null) {
			return false;
		}
		String path = lower(rawPath);
		return path.endsWith(".png")
				|| path.endsWith(".jpg")
				|| path.endsWith(".jpeg")
				|| path.endsWith(".gif")
				|| path.endsWith(".webp")
				|| path.endsWith(".bmp");
	}

	private static String lower(String value) {
		return value.toLowerCase(Locale.ROOT);
	}
}
