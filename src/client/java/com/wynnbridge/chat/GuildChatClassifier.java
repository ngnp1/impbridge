package com.wynnbridge.chat;

import java.util.Locale;
import java.util.regex.Pattern;

/** Classifies and normalizes Wynncraft chat lines without depending on game client state. */
public final class GuildChatClassifier {
	private static final int CHAT_FRAME = 0xCFFFC;
	private static final Pattern SHOUT_LINE = Pattern.compile(
			"^[^:]{1,48}\\s+shouts:\\s+\\S", Pattern.CASE_INSENSITIVE);

	private GuildChatClassifier() {
	}

	/**
	 * Wynncraft shouts have a distinct animated frame and render as
	 * {@code Name shouts: message}. Check both so ordinary chat mentioning
	 * "shouts" is not accidentally sent to the bridge.
	 */
	public static boolean isShout(String raw) {
		if (raw.isEmpty() || raw.codePointAt(0) != CHAT_FRAME) {
			return false;
		}
		return SHOUT_LINE.matcher(stripGlyphs(raw)).find();
	}

	/**
	 * Guild chat and party chat share a leading frame glyph, so check the following
	 * glyph structure as well. Animated glyph codepoints change between messages.
	 */
	public static boolean isGuildChat(String raw) {
		if (raw.isEmpty() || raw.codePointAt(0) != CHAT_FRAME) {
			return false;
		}

		int i = skipGlyphs(raw, 0);
		if (!skipSpace(raw, i)) {
			return false;
		}
		i++;
		if (i >= raw.length() || !isGlyph(raw.codePointAt(i))) {
			return false;
		}
		i = skipGlyphs(raw, i);
		if (!skipSpace(raw, i)) {
			return false;
		}
		i++;

		// A whisper has another glyph between its sender and recipient.
		for (; i < raw.length(); ) {
			int cp = raw.codePointAt(i);
			if (cp == ':') {
				return true;
			}
			if (isGlyph(cp)) {
				return false;
			}
			i += Character.charCount(cp);
		}
		return false;
	}

	/**
	 * Guild event lines (join, leave, invite, rank change) share the leading
	 * frame glyph but carry no badge run and no colon:
	 * {@code FRAME ICON text}. Party chat has the same shape for its own
	 * events, so only lines whose text mentions the guild are accepted.
	 */
	public static boolean isGuildSystem(String raw) {
		if (raw.isEmpty() || raw.codePointAt(0) != CHAT_FRAME) {
			return false;
		}

		int i = skipGlyphs(raw, 0);
		if (!skipSpace(raw, i)) {
			return false;
		}
		i++;

		// A player chat line (guild or party) has a badge run here; system
		// lines go straight into readable text.
		if (i >= raw.length() || isGlyph(raw.codePointAt(i))) {
			return false;
		}

		String text = raw.substring(i).toLowerCase(Locale.ROOT);
		return text.indexOf(':') < 0 && text.contains("guild");
	}

	private static boolean skipSpace(String raw, int i) {
		return i < raw.length() - 1 && raw.codePointAt(i) == ' ';
	}

	private static int skipGlyphs(String raw, int i) {
		while (i < raw.length()) {
			int cp = raw.codePointAt(i);
			if (!isGlyph(cp)) {
				break;
			}
			i += Character.charCount(cp);
		}
		return i;
	}

	private static boolean isGlyph(int cp) {
		int type = Character.getType(cp);
		return type == Character.PRIVATE_USE || type == Character.UNASSIGNED;
	}

	/** First few code points as hex, useful when diagnosing an unfamiliar line. */
	public static String hexPrefix(String raw) {
		StringBuilder out = new StringBuilder("[");
		for (int i = 0, count = 0; i < raw.length() && count < 3; count++) {
			int cp = raw.codePointAt(i);
			i += Character.charCount(cp);
			if (count > 0) {
				out.append(' ');
			}
			out.append(Integer.toHexString(cp).toUpperCase(Locale.ROOT));
		}
		return out.append(']').toString();
	}

	/** Removes formatting codes and font/control glyphs before forwarding chat. */
	public static String stripGlyphs(String raw) {
		StringBuilder out = new StringBuilder(raw.length());
		for (int i = 0; i < raw.length(); ) {
			int cp = raw.codePointAt(i);
			i += Character.charCount(cp);

			if (cp == 0x00A7) {
				if (i < raw.length()) {
					i += Character.charCount(raw.codePointAt(i));
				}
				continue;
			}

			int type = Character.getType(cp);
			if (type == Character.PRIVATE_USE || type == Character.UNASSIGNED
					|| type == Character.FORMAT || type == Character.CONTROL) {
				if (Character.isWhitespace(cp)) {
					out.append(' ');
				}
				continue;
			}

			out.appendCodePoint(cp);
		}
		return out.toString().replaceAll("\\s+", " ").trim();
	}
}
