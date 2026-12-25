package com.wynnbridge.chat;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Converts Discord-only markup into text Minecraft can display. */
public final class DiscordText {
	private static final Pattern CUSTOM_EMOJI = Pattern.compile("<a?:([A-Za-z0-9_]+):\\d+>");

	private DiscordText() {
	}

	/**
	 * Replaces custom Discord emojis with their shortcode, e.g.
	 * {@code <:party_parrot:123>} becomes {@code :party_parrot:}. Minecraft
	 * cannot render the remote image, so the name is the useful fallback.
	 */
	public static String customEmojiAsText(String content) {
		if (content == null || content.isEmpty()) {
			return "";
		}

		Matcher matcher = CUSTOM_EMOJI.matcher(content);
		if (!matcher.find()) {
			return content;
		}

		StringBuilder out = new StringBuilder(content.length());
		int end = 0;
		do {
			out.append(content, end, matcher.start());
			out.append(':').append(matcher.group(1)).append(':');
			end = matcher.end();
		} while (matcher.find());
		out.append(content, end, content.length());
		return out.toString();
	}
}
