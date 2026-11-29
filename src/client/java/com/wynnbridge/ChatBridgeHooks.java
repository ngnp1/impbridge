package com.wynnbridge;

import com.wynnbridge.chat.GuildChatClassifier;
import com.wynnbridge.chat.ImageLinks;
import com.wynnbridge.chat.ImagePreviewManager;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.TextColor;
import net.minecraft.util.Identifier;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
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

	private static void forward(BridgeSocket socket, BridgeConfig config, Text message) {
		String raw = message.getString();
		if (raw == null || raw.isEmpty()) {
			return;
		}
		String cleaned = GuildChatClassifier.stripGlyphs(raw);
		boolean guildChat = GuildChatClassifier.isGuildChat(raw);
		boolean guildSystem = !guildChat && GuildChatClassifier.isGuildSystem(raw);
		boolean shouldForward = config.forwardGuildChat
				&& !cleaned.isEmpty()
				&& (guildSystem || (guildChat && config.pattern().matcher(cleaned).find()));

		if (config.debugChat) {
			WynnBridgeClient.LOGGER.info("chat: [{}] {} {}", shouldForward ? "fwd" : "skip", GuildChatClassifier.hexPrefix(raw), cleaned);
		}
		if (shouldForward) {
			StyleSpriteSource font = findFont(message);
			if (font instanceof StyleSpriteSource.Font) {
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

	/** Bitmap fonts shipped in resources: the Discord icon and the BRIDGE badge. */
	private static final StyleSpriteSource ICON_FONT =
			new StyleSpriteSource.Font(Identifier.of("wynnbridge", "icon"));

	private static final StyleSpriteSource BADGE_FONT =
			new StyleSpriteSource.Font(Identifier.of("wynnbridge", "badge"));

	/** The same arrow and badge, drawn in the mail colour. */
	private static final StyleSpriteSource MAIL_ICON_FONT =
			new StyleSpriteSource.Font(Identifier.of("wynnbridge", "mail_icon"));

	private static final StyleSpriteSource MAIL_BADGE_FONT =
			new StyleSpriteSource.Font(Identifier.of("wynnbridge", "mail_badge"));

	/** Glyphs for the mod's own notices. */
	private static final StyleSpriteSource SYSTEM_ICON_FONT =
			new StyleSpriteSource.Font(Identifier.of("wynnbridge", "system_icon"));

	private static final StyleSpriteSource SYSTEM_BADGE_FONT =
			new StyleSpriteSource.Font(Identifier.of("wynnbridge", "system_badge"));

	private static final String ICON = "\uE001";
	private static final String BADGE = "\uE000";
	private static final String MAIL_ICON = "\uE004";
	private static final String MAIL_BADGE = "\uE003";
	private static final String SYSTEM_ICON = "\uE008";
	private static final String SYSTEM_BADGE = "\uE007";

	/** Zero-width glyph with a negative advance, used to nudge the line left. */
	private static final StyleSpriteSource SHIFT_FONT =
			new StyleSpriteSource.Font(Identifier.of("wynnbridge", "shift"));

	/** Three pixels of left pull for the whole line ({@code \uE00B} is -3 px). */
	private static final String SHIFT = "\uE00B";

	/**
	 * One pixel of right push between the arrow and the badge: Wynncraft's own
	 * channel line keeps a little air there, so without this the pill starts one
	 * column left of the game's badges above it.
	 */
	private static final String BADGE_PULL = "\uE00C";

	/**
	 * Invisible glyphs that advance by an exact number of pixels, so the mail body
	 * can indent by the marker's true width instead of rounding to whole spaces.
	 */
	private static final StyleSpriteSource INDENT_FONT =
			new StyleSpriteSource.Font(Identifier.of("wynnbridge", "indent"));

	private static final int[] INDENT_ADVANCES = {1, 2, 4, 8, 16, 32};
	private static final int INDENT_FIRST = 0xE020;

	/**
	 * Font Wynncraft uses for its own chat lines, mirrored so the bridged line has
	 * the same glyph height and spacing instead of the vanilla defaults.
	 */
	private static volatile StyleSpriteSource chatFont;

	public static String chatFontName() {
		return chatFont instanceof StyleSpriteSource.Font font ? font.id().toString() : "default";
	}

	private static Style withChatFont(Style style) {
		StyleSpriteSource font = chatFont;
		return font == null ? style : style.withFont(font);
	}

	/** First font declared anywhere in the component tree, if any. */
	private static StyleSpriteSource findFont(Text text) {
		StyleSpriteSource font = text.getStyle().getFont();
		if (font != null) {
			return font;
		}
		for (Text sibling : text.getSiblings()) {
			StyleSpriteSource found = findFont(sibling);
			if (found != null) {
				return found;
			}
		}
		return null;
	}

	/** A bridge line: name, text and glyphs each follow their configured colour. */
	public static void showDiscordChat(int nameColor, int messageColor, boolean previews,
			String author, String content, List<BridgeProtocol.Attachment> attachments) {
		showDiscordChat(nameColor, messageColor, previews, author, content, attachments, List.of());
	}

	public static void showDiscordChat(int nameColor, int messageColor, boolean previews,
			String author, String content, List<BridgeProtocol.Attachment> attachments,
			List<BridgeProtocol.Embed> embeds) {
		Set<String> seenUrls = new HashSet<>();
		String displayContent = suppressKlipySourceLinks(content, attachments, embeds);
		MutableText body = linkify(displayContent, messageColor, previews, seenUrls);
		for (BridgeProtocol.Embed embed : embeds) {
			appendPart(body, embedText(embed, messageColor, previews, seenUrls));
		}
		List<BridgeProtocol.Attachment> images = new ArrayList<>(attachments);
		for (BridgeProtocol.Embed embed : embeds) {
			if (!embed.imageUrl().isEmpty()) {
				images.add(new BridgeProtocol.Attachment(embed.imageUrl(), "embed image"));
			}
			if (!embed.thumbnailUrl().isEmpty()) {
				images.add(new BridgeProtocol.Attachment(embed.thumbnailUrl(), "embed thumbnail"));
			}
		}
		for (BridgeProtocol.Attachment attachment : images) {
			if (previews && ImageLinks.isPreviewable(attachment.url())
						&& !seenUrls.add(urlKey(attachment.url()))) {
				continue;
			}
			appendPart(body, attachmentToken(attachment, messageColor, previews));
		}
		themedLine(ICON_FONT, ICON, BADGE_FONT, BADGE, TextColor.fromRgb(messageColor),
				" " + author + ": ", nameColor, body);
	}

	private static MutableText embedText(BridgeProtocol.Embed embed, int color, boolean previews,
			Set<String> seenUrls) {
		MutableText text = Text.empty();
		if (!embed.author().isEmpty()) {
			appendPart(text, colored(embed.author(), color));
		}
		if (!embed.title().isEmpty()) {
			MutableText title = embed.url().isEmpty()
					? colored(embed.title(), color) : link(embed.title(), embed.url(), color, false);
			appendPart(text, title);
		} else if (!embed.url().isEmpty()) {
			appendPart(text, link(embed.url(), embed.url(), color, false));
		}
		if (!embed.description().isEmpty()) {
			appendPart(text, linkify(embed.description(), color, previews, seenUrls));
		}
		for (BridgeProtocol.EmbedField field : embed.fields()) {
			String label = field.name().isEmpty() ? "" : field.name() + ": ";
			appendPart(text, colored(label + field.value(), color));
		}
		if (!embed.footer().isEmpty()) {
			appendPart(text, colored(embed.footer(), color));
		}
		return text;
	}

	private static void appendPart(MutableText target, MutableText part) {
		if (part.getString().isEmpty()) {
			return;
		}
		if (!target.getString().isEmpty()) {
			target.append(Text.literal(" | "));
		}
		target.append(part);
	}

	private static String urlKey(String url) {
		try {
			return URI.create(url.trim()).normalize().toString();
		} catch (IllegalArgumentException e) {
			return url;
		}
	}

	private static final Pattern LINK_PATTERN = Pattern.compile(
			"\\[sticker: (?<sname>[^\\]]{1,64})\\] (?<surl>https?://\\S+)|(?<url>https?://\\S+)");
	private static final Pattern KLIPY_PAGE_LINK_PATTERN = Pattern.compile(
			"https?://(?:www\\.)?klipy\\.com/sites/[^\\s<>]+", Pattern.CASE_INSENSITIVE);

	private static String suppressKlipySourceLinks(String content,
			List<BridgeProtocol.Attachment> attachments, List<BridgeProtocol.Embed> embeds) {
		if (content == null || content.isEmpty()) {
			return content;
		}
		boolean hasKlipyImage = attachments.stream().anyMatch(attachment -> ImageLinks.isKlipyImage(attachment.url()));
		if (!hasKlipyImage) {
			hasKlipyImage = embeds.stream().anyMatch(embed ->
					ImageLinks.isKlipyImage(embed.imageUrl()) || ImageLinks.isKlipyImage(embed.thumbnailUrl()));
		}
		if (!hasKlipyImage) {
			return content;
		}

		Matcher matcher = KLIPY_PAGE_LINK_PATTERN.matcher(content);
		StringBuffer cleaned = new StringBuffer();
		while (matcher.find()) {
			if (ImageLinks.isKlipyPage(matcher.group())) {
				matcher.appendReplacement(cleaned, "");
			} else {
				matcher.appendReplacement(cleaned, Matcher.quoteReplacement(matcher.group()));
			}
		}
		matcher.appendTail(cleaned);
		return cleaned.toString().replaceAll("[ \\t]{2,}", " ").trim();
	}

	/** Clickable http(s) URLs, plus image/GIF labels with the hover-preview marker. */
	private static MutableText linkify(String content, int color, boolean previews, Set<String> seenUrls) {
		MutableText out = Text.empty();
		if (content == null || content.isEmpty()) {
			return out;
		}
		Matcher matcher = LINK_PATTERN.matcher(content);
		int last = 0;
		while (matcher.find()) {
			if (matcher.start() > last) {
				out.append(colored(content.substring(last, matcher.start()), color));
			}
			String stickerName = matcher.group("sname");
			String url = stickerName != null ? matcher.group("surl") : matcher.group("url");
			if (previews && ImageLinks.isPreviewable(url) && !seenUrls.add(urlKey(url))) {
				last = matcher.end();
				continue;
			}
			String label;
			if (stickerName != null) {
				label = "[sticker: " + stickerName + "]";
			} else if (ImageLinks.isPreviewable(url)) {
				label = ImageLinks.label(url);
			} else {
				label = url;
			}
			out.append(link(label, url, color, previews && ImageLinks.isPreviewable(url)));
			last = matcher.end();
		}
		if (last < content.length()) {
			out.append(colored(content.substring(last), color));
		}
		return out;
	}

	private static MutableText attachmentToken(BridgeProtocol.Attachment attachment, int color,
			boolean previews) {
		String url = attachment.url();
		boolean preview = previews && ImageLinks.isPreviewable(url);
		String label = preview ? ImageLinks.label(url) : "[" + attachmentName(attachment.name()) + "]";
		return link(label, url, color, preview);
	}

	private static String attachmentName(String name) {
		if (name == null) {
			return "attachment";
		}
		String cleaned = name.replaceAll("[\\p{Cntrl}\\[\\]]", "").trim();
		if (cleaned.isEmpty()) {
			return "attachment";
		}
		return cleaned.length() > 40 ? cleaned.substring(0, 37) + "..." : cleaned;
	}

	private static MutableText colored(String text, int color) {
		return Text.literal(text).styled(style -> withChatFont(style.withColor(TextColor.fromRgb(color))));
	}

	private static MutableText link(String label, String url, int color, boolean preview) {
		Style style = withChatFont(Style.EMPTY.withColor(TextColor.fromRgb(color)).withUnderline(true));
		try {
			style = style.withClickEvent(new ClickEvent.OpenUrl(URI.create(url)));
			style = style.withHoverEvent(new HoverEvent.ShowText(Text.literal(
					preview ? ImagePreviewManager.HOVER_MARKER + url : "Open " + url)));
		} catch (IllegalArgumentException ignored) {
			// Leave the label as plain text when the URL is not a valid URI.
		}
		return Text.literal(label).setStyle(style);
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
		themedLine(MAIL_ICON_FONT, MAIL_ICON, MAIL_BADGE_FONT, MAIL_BADGE,
				" ", MAIL_COLOR, heading, MAIL_COLOR);
		showMailBlank();

		TextRenderer renderer = MinecraftClient.getInstance().textRenderer;
		Style markerStyle = withChatFont(Style.EMPTY
				.withColor(TextColor.fromRgb(MAIL_COLOR)).withBold(true));
		Style bodyStyle = withChatFont(Style.EMPTY.withColor(TextColor.fromRgb(MAIL_BRIGHT_COLOR)));

		int width = Math.max(40, chatLineWidth());
		int markerWidth = renderer.getWidth(Text.literal(MAIL_BODY_MARKER).setStyle(markerStyle));

		// Every line breaks at the same width and indents by the marker's exact
		// pixel width, so the body text lines up under itself.
		List<String> lines = wrapBody(content,
				Math.max(1, width - markerWidth - MAIL_WRAP_MARGIN));

		// One message keeps the body a single chat entry; the chat HUD starts a
		// new line at every explicit newline, and each line already fits.
		MutableText body = Text.empty();
		for (int i = 0; i < lines.size(); i++) {
			if (i == 0) {
				body.append(Text.literal(MAIL_BODY_MARKER).setStyle(markerStyle));
			} else {
				body.append(Text.literal("\n").setStyle(bodyStyle));
				body.append(indentPrefix(markerWidth));
			}
			body.append(Text.literal(lines.get(i)).setStyle(bodyStyle));
		}
		post(body);
	}

	/** An invisible prefix that advances exactly {@code width} pixels. */
	private static MutableText indentPrefix(int width) {
		MutableText prefix = Text.empty();
		for (int i = INDENT_ADVANCES.length - 1; i >= 0 && width > 0; i--) {
			if (width >= INDENT_ADVANCES[i]) {
				width -= INDENT_ADVANCES[i];
				prefix.append(Text.literal(new String(Character.toChars(INDENT_FIRST + i)))
						.setStyle(Style.EMPTY.withFont(INDENT_FONT)));
			}
		}
		return prefix;
	}

	/** The width in pixels the chat HUD wraps at, matching how it breaks messages. */
	private static int chatLineWidth() {
		MinecraftClient client = MinecraftClient.getInstance();
		double chatWidth = client.options.getChatWidth().getValue();
		double chatScale = client.options.getChatScale().getValue();
		return (int) Math.floor(ChatHud.getWidth(chatWidth) / chatScale);
	}

	/**
	 * Greedy word wrap of the body at the pixel width left over after the marker,
	 * which is the same for every line because the indent matches the marker.
	 */
	private static List<String> wrapBody(String content, int limit) {
		TextRenderer renderer = MinecraftClient.getInstance().textRenderer;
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

	private static int measuredWidth(TextRenderer renderer, Style style, String text) {
		return renderer.getWidth(Text.literal(text).setStyle(style));
	}

	/** A mail notice drawn in the mail theme. */
	public static void showMailNotice(String text) {
		themedLine(MAIL_ICON_FONT, MAIL_ICON, MAIL_BADGE_FONT, MAIL_BADGE,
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

		MutableText line = themedHead(MAIL_ICON_FONT, MAIL_ICON, MAIL_BADGE_FONT, MAIL_BADGE);
		line.append(Text.literal(" You have ").styled(style -> withChatFont(style.withColor(amber))));
		line.append(Text.literal(count == 0 ? "no" : Integer.toString(count))
				.styled(style -> withChatFont(style.withColor(bright))));
		line.append(Text.literal(suffix).styled(style -> withChatFont(style.withColor(amber))));
		post(line);
	}

	/**
	 * A blank line, used to separate the inbox head from its mails and the unread
	 * block from the read one.
	 */
	public static void showMailBlank() {
		post(Text.literal(" "));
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

		MutableText line = Text.empty();
		line.append(Text.literal("    " + (read ? "<r>" : "<unr>"))
				.styled(style -> withChatFont(style.withColor(read ? amber : bright))));
		line.append(Text.literal(" #" + number).styled(style -> withChatFont(style.withColor(bright))));
		line.append(Text.literal(trimmed.isEmpty() ? " " : " " + trimmed + " ")
				.styled(style -> withChatFont(style.withColor(amber))));
		line.append(Text.literal("from").styled(style -> withChatFont(style.withColor(bright))));
		line.append(Text.literal(" " + sender).styled(style -> withChatFont(style.withColor(amber))));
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

		MutableText line = Text.empty();
		line.append(Text.literal("    #" + number).styled(style -> withChatFont(style.withColor(bright))));
		line.append(Text.literal(trimmed.isEmpty() ? " " : " " + trimmed + " ")
				.styled(style -> withChatFont(style.withColor(amber))));
		line.append(Text.literal("to").styled(style -> withChatFont(style.withColor(bright))));
		line.append(Text.literal(" " + recipient).styled(style -> withChatFont(style.withColor(amber))));
		post(line);
	}

	/**
	 * One themed chat line: shift, arrow, badge, then a prefix and the body text.
	 * Notices pass a single space as the prefix, so they read as {@code badge text}.
	 */
	private static void themedLine(StyleSpriteSource iconFont, String icon,
			StyleSpriteSource badgeFont, String badge,
			String prefix, int prefixRgb, String body, int bodyRgb) {
		themedLine(iconFont, icon, badgeFont, badge, null, prefix, prefixRgb, body, bodyRgb);
	}

	private static void themedLine(StyleSpriteSource iconFont, String icon,
			StyleSpriteSource badgeFont, String badge, TextColor headColor,
			String prefix, int prefixRgb, MutableText body) {
		MutableText line = themedHead(iconFont, icon, badgeFont, badge, headColor);
		line.append(Text.literal(prefix).styled(style -> withChatFont(style.withColor(TextColor.fromRgb(prefixRgb)))));
		line.append(body);
		post(line);
	}

	private static void themedLine(StyleSpriteSource iconFont, String icon,
			StyleSpriteSource badgeFont, String badge, TextColor headColor,
			String prefix, int prefixRgb, String body, int bodyRgb) {
		TextColor prefixColor = TextColor.fromRgb(prefixRgb);
		TextColor bodyColor = TextColor.fromRgb(bodyRgb);

		MutableText line = themedHead(iconFont, icon, badgeFont, badge, headColor);
		line.append(Text.literal(prefix).styled(style -> withChatFont(style.withColor(prefixColor))));
		line.append(Text.literal(body).styled(style -> withChatFont(style.withColor(bodyColor))));
		post(line);
	}

	/** Shift, arrow and badge: the unstyled glyph run every themed line starts with. */
	private static MutableText themedHead(StyleSpriteSource iconFont, String icon,
			StyleSpriteSource badgeFont, String badge) {
		return themedHead(iconFont, icon, badgeFont, badge, null);
	}

	/**
	 * The same head, optionally tinted. The arrow and bridge badge textures are
	 * white/grey masks, so the tint colour is the colour they render in; mail and
	 * system glyphs pass no colour and keep their baked-in textures.
	 */
	private static MutableText themedHead(StyleSpriteSource iconFont, String icon,
			StyleSpriteSource badgeFont, String badge, TextColor glyphColor) {
		// The root must stay unstyled: a style on the root is inherited by the
		// appended siblings, which would draw the whole line in the badge font.
		MutableText line = Text.empty();
		line.append(Text.literal(SHIFT).styled(style -> style.withFont(SHIFT_FONT)));
		line.append(Text.literal(icon).styled(style -> tinted(style.withFont(iconFont), glyphColor)));
		line.append(Text.literal(BADGE_PULL).styled(style -> style.withFont(SHIFT_FONT)));
		line.append(Text.literal(badge).styled(style -> tinted(style.withFont(badgeFont), glyphColor)));
		return line;
	}

	private static Style tinted(Style style, TextColor color) {
		return color == null ? style : style.withColor(color);
	}

	/** A notice from the mod itself, drawn on the SYSTEM badge. */
	public static void showSystem(String message) {
		themedLine(SYSTEM_ICON_FONT, SYSTEM_ICON, SYSTEM_BADGE_FONT, SYSTEM_BADGE,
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

	private static void post(MutableText text) {
		MinecraftClient client = MinecraftClient.getInstance();
		client.execute(() -> {
			if (client.inGameHud != null) {
				client.inGameHud.getChatHud().addMessage(text);
			}
		});
	}
}
