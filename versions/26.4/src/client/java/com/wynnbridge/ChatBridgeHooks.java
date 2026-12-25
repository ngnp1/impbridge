package com.wynnbridge;

import com.wynnbridge.chat.GuildChatClassifier;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;


/**
 * Incoming chat handling.
 *
 * Guild chat is read client-side from {@link ClientReceiveMessageEvents#ALLOW_GAME}
 * and forwarded to the bridge. Discord and mail messages are injected straight
 * into the chat HUD, so they are never sent to the server.
 */
public final class ChatBridgeHooks {
	private ChatBridgeHooks() {
	}

	public static void register(BridgeSocket socket, BridgeConfig config) {
		// ALLOW_GAME fires before MODIFY_GAME, i.e. before other client mods rewrite
		// the line, so every client forwards the text the server actually sent.
		// Reading the rewritten text (GAME) made the payload depend on each player's
		// own chat-mod config: Wynntils' nickname reveal turns "nick" into
		// "RealName/nick" (or "RealName" alone), so two players with different
		// settings sent different text for the same message and the server's content
		// dedupe let both through. Returning true keeps the message on screen.
		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
			if (!overlay) {
				forward(socket, config, message);
			}
			return true;
		});
	}

	private static void forward(BridgeSocket socket, BridgeConfig config, Component message) {
		String raw = message.getString();
		if (raw == null || raw.isEmpty()) {
			return;
		}
		String cleaned = GuildChatClassifier.stripGlyphs(raw);
		boolean guildChat = GuildChatClassifier.isGuildChat(raw);
		boolean guildSystem = !guildChat && GuildChatClassifier.isGuildSystem(raw);
		boolean shouldForward = !cleaned.isEmpty()
				&& (guildSystem || (guildChat && config.pattern().matcher(cleaned).find()));

		if (config.debugChat) {
			WynnBridgeClient.LOGGER.info("chat: [{}] {} {}", shouldForward ? "fwd" : "skip", GuildChatClassifier.hexPrefix(raw), cleaned);
		}
		if (shouldForward) {
			FontDescription font = findFont(message);
			if (font instanceof FontDescription.Resource) {
				chatFont = font;
			}
			socket.sendChat(cleaned);
		}
	}


	/** Colour of the sender name on a mail line. */
	private static final int MAIL_COLOR = 0xFFB86C;

	/** The brighter mail colour: the unread count and every mail badge. */
	private static final int MAIL_BRIGHT_COLOR = 0xFFE3C5;

	/** Colour used for the mod's own notices, drawn on the SYSTEM badge. */
	private static final int SYSTEM_COLOR = 0x50FA7B;

	/** Native Wynncraft fonts used for the chat emblem and pill labels. */
	private static final FontDescription PREFIX_FONT =
			new FontDescription.Resource(Identifier.fromNamespaceAndPath("minecraft", "chat/prefix"));

	private static final FontDescription PILL_FONT =
			new FontDescription.Resource(Identifier.fromNamespaceAndPath("minecraft", "banner/pill"));

	private static final int[] PREFIX_SHIELD = {0xCFFFC, 0xE006, 0xCFFFF, 0xE002, 0xCFFFE};

	private static final int PILL_LEFT_CAP = 0xE060;
	private static final int PILL_RIGHT_CAP = 0xE062;
	private static final int PILL_LETTER_BASE = 0xE030;
	private static final int PILL_FILL = 0xCFFFF;
	private static final int PILL_ALPHABET_SIZE = 26;


	/** Zero-width glyph with a negative advance, used to nudge the line left. */


	/**
	 * Invisible glyphs that advance by an exact number of pixels, so the mail body
	 * can indent by the marker's true width instead of rounding to whole spaces.
	 */
	private static final FontDescription INDENT_FONT =
			new FontDescription.Resource(Identifier.fromNamespaceAndPath("wynnbridge", "indent"));

	private static final int[] INDENT_ADVANCES = {1, 2, 4, 8, 16, 32};
	private static final int INDENT_FIRST = 0xE020;

	/**
	 * Font Wynncraft uses for its own chat lines, mirrored so the bridged line has
	 * the same glyph height and spacing instead of the vanilla defaults.
	 */
	private static volatile FontDescription chatFont;


	private static Style withChatFont(Style style) {
		FontDescription font = chatFont;
		return font == null ? style : style.withFont(font);
	}

	/** First font declared anywhere in the component tree, if any. */
	private static FontDescription findFont(Component text) {
		FontDescription font = text.getStyle().getFont();
		if (font != null) {
			return font;
		}
		for (Component sibling : text.getSiblings()) {
			FontDescription found = findFont(sibling);
			if (found != null) {
				return found;
			}
		}
		return null;
	}

	/** A bridge line: name, text and glyphs each follow their configured colour. */
	public static void showDiscordChat(int nameColor, int messageColor, String author, String content,
			List<BridgeProtocol.Embed> embeds, List<String> images) {
		MutableComponent body = linkify(content, messageColor);
		for (BridgeProtocol.Embed embed : embeds) {
			appendPart(body, embedText(embed, messageColor));
		}
		for (String image : images) {
			appendPart(body, imageLink(image, messageColor));
		}
		TextColor badgeColor = TextColor.fromRgb(messageColor);
		themedLine("bridge", badgeColor, badgeColor,
				" " + author + ": ", nameColor, body);
	}

	private static MutableComponent embedText(BridgeProtocol.Embed embed, int color) {
		MutableComponent text = Component.empty();
		if (!embed.author().isEmpty()) {
			appendPart(text, linkify(embed.author(), color));
		}
		if (!embed.title().isEmpty()) {
			appendPart(text, colored(embed.title(), color));
		}
		if (!embed.url().isEmpty()) {
			appendPart(text, link(embed.url(), color));
		}
		if (!embed.description().isEmpty()) {
			appendPart(text, linkify(embed.description(), color));
		}
		for (BridgeProtocol.EmbedField field : embed.fields()) {
			String label = field.name().isEmpty() ? "" : field.name() + ": ";
			MutableComponent value = colored(label, color);
			value.append(linkify(field.value(), color));
			appendPart(text, value);
		}
		if (!embed.footer().isEmpty()) {
			appendPart(text, linkify(embed.footer(), color));
		}
		return text;
	}

	private static void appendPart(MutableComponent target, MutableComponent part) {
		if (part.getString().isEmpty()) {
			return;
		}
		if (!target.getString().isEmpty()) {
			target.append(Component.literal(" | "));
		}
		target.append(part);
	}

	private static final String LINK_LABEL = "[random link]";
	private static final String IMAGE_LINK_LABEL = "[random image]";
	private static final Pattern LINK_PATTERN = Pattern.compile("https://\\S+", Pattern.CASE_INSENSITIVE);

	/** Clickable HTTPS URLs in relayed text and embed content. */
	private static MutableComponent linkify(String content, int color) {
		MutableComponent out = Component.empty();
		if (content == null || content.isEmpty()) {
			return out;
		}
		Matcher matcher = LINK_PATTERN.matcher(content);
		int last = 0;
		while (matcher.find()) {
			if (matcher.start() > last) {
				out.append(colored(content.substring(last, matcher.start()), color));
			}
			String url = matcher.group();
			out.append(link(url, color));
			last = matcher.end();
		}
		if (last < content.length()) {
			out.append(colored(content.substring(last), color));
		}
		return out;
	}


	private static MutableComponent colored(String text, int color) {
		return Component.literal(text).withStyle(style -> withChatFont(style.withColor(TextColor.fromRgb(color))));
	}

	private static MutableComponent link(String url, int color) {
		return clickableUrl(url, LINK_LABEL, color);
	}

	private static MutableComponent imageLink(String url, int color) {
		return BridgeProtocol.isDiscordImageUrl(url)
				? clickableUrl(url, IMAGE_LINK_LABEL, color) : colored(url, color);
	}

	private static MutableComponent clickableUrl(String url, String label, int color) {
		URI uri;
		try {
			uri = URI.create(url);
		} catch (IllegalArgumentException ignored) {
			return colored(url, color);
		}
		if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null) {
			return colored(url, color);
		}

		Style style = withChatFont(Style.EMPTY.withColor(TextColor.fromRgb(color)).withUnderlined(true));
		style = style.withClickEvent(new ClickEvent.OpenUrl(uri));
		style = style.withHoverEvent(new HoverEvent.ShowText(Component.literal("Open " + url)));
		return Component.literal(label).setStyle(style);
	}

	/** A read mail: {@code sender: "title"} on one line, a gap, then the body. */
	public static void showMail(String sender, String title, String content) {
		String trimmed = title == null ? "" : title.trim();
		String heading = trimmed.isEmpty()
				? sender + ":"
				: sender + ": \"" + trimmed + "\"";
		showMailBody(heading, content);
	}

	/** A sent mail: {@code to recipient: "title"} on one line, a gap, then the body. */
	public static void showSentMail(String recipient, String title, String content) {
		String trimmed = title == null ? "" : title.trim();
		String heading = trimmed.isEmpty()
				? "to " + recipient + ":"
				: "to " + recipient + ": \"" + trimmed + "\"";
		showMailBody(heading, content);
	}

	/** The marker drawn before every opened mail body. */
	private static final String MAIL_BODY_MARKER = "> ";

	/** Safety margin so the chat HUD never re-wraps a line this mod already wrapped. */
	private static final int MAIL_WRAP_MARGIN = 2;

	/** The badge line with {@code heading}, a gap, then the wrapped body lines. */
	private static void showMailBody(String heading, String content) {
		themedLine("mail", TextColor.fromRgb(MAIL_BRIGHT_COLOR), TextColor.fromRgb(MAIL_BRIGHT_COLOR),
				" ", MAIL_COLOR, heading, MAIL_COLOR);
		showMailBlank();

		Font renderer = Minecraft.getInstance().font;
		Style markerStyle = withChatFont(Style.EMPTY
				.withColor(TextColor.fromRgb(MAIL_COLOR)).withBold(true));
		Style bodyStyle = withChatFont(Style.EMPTY.withColor(TextColor.fromRgb(MAIL_BRIGHT_COLOR)));

		int width = Math.max(40, chatLineWidth());
		int markerWidth = renderer.width(Component.literal(MAIL_BODY_MARKER).setStyle(markerStyle));

		// Every line breaks at the same width and indents by the marker's exact
		// pixel width, so the body text lines up under itself.
		List<String> lines = wrapBody(content,
				Math.max(1, width - markerWidth - MAIL_WRAP_MARGIN));

		// One message keeps the body a single chat entry; the chat HUD starts a
		// new line at every explicit newline, and each line already fits.
		MutableComponent body = Component.empty();
		for (int i = 0; i < lines.size(); i++) {
			if (i == 0) {
				body.append(Component.literal(MAIL_BODY_MARKER).setStyle(markerStyle));
			} else {
				body.append(Component.literal("\n").setStyle(bodyStyle));
				body.append(indentPrefix(markerWidth));
			}
			body.append(Component.literal(lines.get(i)).setStyle(bodyStyle));
		}
		post(body);
	}

	/** An invisible prefix that advances exactly {@code width} pixels. */
	private static MutableComponent indentPrefix(int width) {
		MutableComponent prefix = Component.empty();
		for (int i = INDENT_ADVANCES.length - 1; i >= 0 && width > 0; i--) {
			if (width >= INDENT_ADVANCES[i]) {
				width -= INDENT_ADVANCES[i];
				prefix.append(Component.literal(new String(Character.toChars(INDENT_FIRST + i)))
						.setStyle(Style.EMPTY.withFont(INDENT_FONT)));
			}
		}
		return prefix;
	}

	/** The width in pixels the chat HUD wraps at, matching how it breaks messages. */
	private static int chatLineWidth() {
		Minecraft client = Minecraft.getInstance();
		double chatWidth = client.options.chatWidth().get();
		double chatScale = client.options.chatScale().get();
		return (int) Math.floor(ChatComponent.getWidth(chatWidth) / chatScale);
	}

	/**
	 * Greedy word wrap of the body at the pixel width left over after the marker,
	 * which is the same for every line because the indent matches the marker.
	 */
	private static List<String> wrapBody(String content, int limit) {
		Font renderer = Minecraft.getInstance().font;
		Style style = withChatFont(Style.EMPTY.withColor(TextColor.fromRgb(MAIL_BRIGHT_COLOR)));

		List<String> lines = new ArrayList<>();
		StringBuilder current = new StringBuilder();

		for (String word : content.trim().split("\\s+")) {
			if (word.isEmpty()) {
				continue;
			}
			String candidate = current.isEmpty() ? word : current + " " + word;
			if (measuredWidth(renderer, style, candidate) <= limit) {
				current.setLength(0);
				current.append(candidate);
				continue;
			}

			if (!current.isEmpty()) {
				lines.add(current.toString());
				current.setLength(0);
			}

			// A single word can still be wider than the line, so split it by
			// code point rather than mid-surrogate.
			String rest = word;
			while (measuredWidth(renderer, style, rest) > limit) {
				int cut = rest.offsetByCodePoints(0, 1);
				while (cut < rest.length()) {
					int next = rest.offsetByCodePoints(cut, 1);
					if (measuredWidth(renderer, style, rest.substring(0, next)) > limit) {
						break;
					}
					cut = next;
				}
				lines.add(rest.substring(0, cut));
				rest = rest.substring(cut);
			}
			current.append(rest);
		}

		if (!current.isEmpty()) {
			lines.add(current.toString());
		}
		if (lines.isEmpty()) {
			lines.add("");
		}
		return lines;
	}

	private static int measuredWidth(Font renderer, Style style, String text) {
		return renderer.width(Component.literal(text).setStyle(style));
	}

	/** A mail notice drawn in the mail theme. */
	public static void showMailNotice(String text) {
		themedLine("mail", TextColor.fromRgb(MAIL_BRIGHT_COLOR), TextColor.fromRgb(MAIL_BRIGHT_COLOR),
				" ", MAIL_COLOR, text, MAIL_COLOR);
	}

	/**
	 * {@code You have 5 new Mails!} with only the count in the brighter mail
	 * colour, for both the login notice and the {@code /mail inbox} header.
	 * An empty inbox reads {@code You have no new Mail.}
	 */
	public static void showMailCount(int count) {
		TextColor amber = TextColor.fromRgb(MAIL_COLOR);
		TextColor bright = TextColor.fromRgb(MAIL_BRIGHT_COLOR);

		String suffix;
		if (count <= 0) {
			suffix = " new mail.";
		} else if (count == 1) {
			suffix = " new mail!";
		} else {
			suffix = " new mails!";
		}

		MutableComponent line = themedHead("mail", TextColor.fromRgb(MAIL_BRIGHT_COLOR),
				TextColor.fromRgb(MAIL_BRIGHT_COLOR));
		line.append(Component.literal(" You have ").withStyle(style -> withChatFont(style.withColor(amber))));
		line.append(Component.literal(count == 0 ? "no" : Integer.toString(count))
				.withStyle(style -> withChatFont(style.withColor(bright))));
		line.append(Component.literal(suffix).withStyle(style -> withChatFont(style.withColor(amber))));
		post(line);
	}

	/**
	 * A blank line, used to separate the inbox head from its mails and the unread
	 * block from the read one.
	 */
	public static void showMailBlank() {
		post(Component.literal(" "));
	}

	/**
	 * A continuation line under a mail notice: no badge, indented to line up with
	 * the text of the badge line above it, with the inbox position and the word
	 * "from" in the brighter colour. {@code <unr>}/{@code <r>} mark whether the
	 * mail has been opened. Positions count the stored mail only, so they start at
	 * 1 again once the earlier ones are cleared.
	 */
	public static void showMailEntry(int number, boolean read, String title, String sender) {
		TextColor amber = TextColor.fromRgb(MAIL_COLOR);
		TextColor bright = TextColor.fromRgb(MAIL_BRIGHT_COLOR);
		String trimmed = title == null ? "" : title.trim();

		MutableComponent line = Component.empty();
		line.append(Component.literal("    " + (read ? "<r>" : "<unr>"))
				.withStyle(style -> withChatFont(style.withColor(read ? amber : bright))));
		line.append(Component.literal(" #" + number).withStyle(style -> withChatFont(style.withColor(bright))));
		line.append(Component.literal(trimmed.isEmpty() ? " " : " " + trimmed + " ")
				.withStyle(style -> withChatFont(style.withColor(amber))));
		line.append(Component.literal("from").withStyle(style -> withChatFont(style.withColor(bright))));
		line.append(Component.literal(" " + sender).withStyle(style -> withChatFont(style.withColor(amber))));
		post(line);
	}

	/**
	 * An entry in the sent inbox: the same layout as {@link #showMailEntry} without
	 * the read tags, naming the recipient instead of the sender.
	 */
	public static void showSentEntry(int number, String title, String recipient) {
		TextColor amber = TextColor.fromRgb(MAIL_COLOR);
		TextColor bright = TextColor.fromRgb(MAIL_BRIGHT_COLOR);
		String trimmed = title == null ? "" : title.trim();

		MutableComponent line = Component.empty();
		line.append(Component.literal("    #" + number).withStyle(style -> withChatFont(style.withColor(bright))));
		line.append(Component.literal(trimmed.isEmpty() ? " " : " " + trimmed + " ")
				.withStyle(style -> withChatFont(style.withColor(amber))));
		line.append(Component.literal("to").withStyle(style -> withChatFont(style.withColor(bright))));
		line.append(Component.literal(" " + recipient).withStyle(style -> withChatFont(style.withColor(amber))));
		post(line);
	}

	/**
	 * One themed chat line: native shield, pill badge, then prefix and body.
	 * Notices pass a single space as the prefix, so they read as {@code badge text}.
	 */
	private static void themedLine(String badge, TextColor iconColor, TextColor badgeColor,
			String prefix, int prefixRgb, MutableComponent body) {
		MutableComponent line = themedHead(badge, iconColor, badgeColor);
		line.append(Component.literal(prefix).withStyle(style -> withChatFont(style.withColor(TextColor.fromRgb(prefixRgb)))));
		line.append(body);
		post(line);
	}

	private static void themedLine(String badge, TextColor iconColor, TextColor badgeColor,
			String prefix, int prefixRgb, String body, int bodyRgb) {
		TextColor prefixColor = TextColor.fromRgb(prefixRgb);
		TextColor bodyColor = TextColor.fromRgb(bodyRgb);

		MutableComponent line = themedHead(badge, iconColor, badgeColor);
		line.append(Component.literal(prefix).withStyle(style -> withChatFont(style.withColor(prefixColor))));
		line.append(Component.literal(body).withStyle(style -> withChatFont(style.withColor(bodyColor))));
		post(line);
	}

	/** Native guild shield and pill badge: the glyph run each themed line starts with. */
	private static MutableComponent themedHead(String badge, TextColor iconColor, TextColor badgeColor) {
		MutableComponent line = Component.empty();
		line.append(Component.literal(prefixShieldGlyphs() + " ")
				.withStyle(style -> style.withFont(PREFIX_FONT).withColor(iconColor)));
		line.append(Component.literal(pillLabel(badge))
				.withStyle(style -> style.withFont(PILL_FONT).withColor(badgeColor)));
		return line;
	}

	static String prefixShieldGlyphs() {
		StringBuilder out = new StringBuilder();
		for (int glyph : PREFIX_SHIELD) {
			out.appendCodePoint(glyph);
		}
		return out.toString();
	}

	/** Build a Wynncraft pill-font label from its cap, fill, and lowercase letter glyphs. */
	static String pillLabel(String label) {
		StringBuilder out = new StringBuilder();
		out.appendCodePoint(PILL_LEFT_CAP).appendCodePoint(PILL_FILL);
		for (int i = 0; i < label.length(); i++) {
			int letter = Character.toLowerCase(label.charAt(i)) - 'a';
			if (letter >= 0 && letter < PILL_ALPHABET_SIZE) {
				out.appendCodePoint(PILL_LETTER_BASE + letter).appendCodePoint(PILL_FILL);
			}
		}
		out.appendCodePoint(PILL_RIGHT_CAP);
		return out.toString();
	}

	/** A notice from the mod itself, drawn on the SYSTEM badge. */
	public static void showSystem(String message) {
		themedLine("system", TextColor.fromRgb(SYSTEM_COLOR), TextColor.fromRgb(SYSTEM_COLOR),
				" ", SYSTEM_COLOR, sentence(message), SYSTEM_COLOR);
	}

	/** Capitalises the first letter and closes the sentence with a full stop. */
	static String sentence(String message) {
		if (message == null || message.isEmpty()) {
			return message == null ? "" : message;
		}
		String text = message.trim();
		if (text.isEmpty()) {
			return text;
		}

		int first = text.codePointAt(0);
		String head = new String(Character.toChars(Character.toUpperCase(first))) + text.substring(Character.charCount(first));

		char last = head.charAt(head.length() - 1);
		boolean closed = last == '.' || last == '!' || last == '?' || last == '\u2026';
		return closed ? head : head + ".";
	}

	private static void post(MutableComponent text) {
		Minecraft client = Minecraft.getInstance();
		client.execute(() -> {
			client.gui.hud.getChat().addClientSystemMessage(text);
		});
	}
}
