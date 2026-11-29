package com.wynnbridge;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Settings stored in {@code config/wynnbridge.json}. The file is created with
 * defaults on first launch and can be re-read with {@code /bridge reload}.
 */
public final class BridgeConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	/** WebSocket endpoint of the bot's bridge server. */
	public String url = "ws://127.0.0.1:8765/ws";

	/** Token from /bridge_link in Discord. */
	public String token = "";

	/** Forward matching guild chat lines to Discord. */
	public boolean forwardGuildChat = true;

	/** Show messages relayed from Discord in the Minecraft chat HUD. */
	public boolean showDiscordChat = true;

	/** Show hover previews for image and GIF links relayed from Discord. */
	public boolean showImagePreviews = true;

	/** Preview box size as a percentage of the game window. */
	public int imagePreviewSize = 40;

	/** Colour of bridged Discord chat lines, as {@code #RRGGBB}. */
	public static final String DEFAULT_CHAT_COLOR = "#FD4988";

	/** Colour of the sender name on bridged Discord chat lines. */
	public static final String DEFAULT_CHAT_NAME_COLOR = "#CF0042";

	public String chatColor = DEFAULT_CHAT_COLOR;

	public String chatNameColor = DEFAULT_CHAT_NAME_COLOR;

	/** Log every incoming chat line so the guild pattern can be tuned. */
	public boolean debugChat = false;

	/**
	 * Lines matching this regex are treated as guild chat. It is matched against
	 * the readable text (icon glyphs and colour codes stripped), because
	 * Wynncraft changes the icon glyphs it uses from message to message.
	 */
	public String guildPattern = "^[^:]{1,48}: \\S";

	private transient Pattern compiledPattern;
	private transient int cachedChatColor = -1;
	private transient int cachedChatNameColor = -1;

	public static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve("wynnbridge.json");
	}

	public static BridgeConfig load() {
		Path file = path();
		BridgeConfig loaded = new BridgeConfig();

		if (Files.exists(file)) {
			try (Reader reader = Files.newBufferedReader(file)) {
				BridgeConfig parsed = GSON.fromJson(reader, BridgeConfig.class);
				if (parsed != null) {
					loaded = parsed;
				}
			} catch (IOException | RuntimeException e) {
				WynnBridgeClient.LOGGER.warn("Could not read {}, using defaults", file, e);
			}
		}

		loaded.save();
		return loaded;
	}

	/**
	 * Re-reads the file into this instance so edits apply without restarting
	 * the game. Missing keys keep their defaults.
	 */
	public void reload() {
		Path file = path();
		if (!Files.exists(file)) {
			WynnBridgeClient.LOGGER.warn("No config at {}, keeping current settings", file);
			return;
		}

		BridgeConfig parsed;
		try (Reader reader = Files.newBufferedReader(file)) {
			parsed = GSON.fromJson(reader, BridgeConfig.class);
		} catch (IOException | RuntimeException e) {
			WynnBridgeClient.LOGGER.warn("Could not read {}, keeping current settings", file, e);
			return;
		}
		if (parsed == null) {
			WynnBridgeClient.LOGGER.warn("{} is empty, keeping current settings", file);
			return;
		}

		if (parsed.url != null) {
			url = parsed.url;
		}
		if (parsed.token != null) {
			token = parsed.token;
		}
		if (parsed.guildPattern != null) {
			guildPattern = parsed.guildPattern;
		}
		if (parsed.chatColor != null) {
			chatColor = parsed.chatColor;
		}
		if (parsed.chatNameColor != null) {
			chatNameColor = parsed.chatNameColor;
		}
		forwardGuildChat = parsed.forwardGuildChat;
		showDiscordChat = parsed.showDiscordChat;
		showImagePreviews = parsed.showImagePreviews;
		imagePreviewSize = parsed.imagePreviewSize;
		debugChat = parsed.debugChat;
		compiledPattern = null;
		cachedChatColor = -1;
		cachedChatNameColor = -1;
	}

	/**
	 * Validates, applies and persists a new guild pattern.
	 *
	 * @return {@code null} on success, otherwise the pattern error
	 */
	public String setPattern(String regex) {
		try {
			compiledPattern = Pattern.compile(regex);
		} catch (PatternSyntaxException e) {
			return e.getDescription();
		}
		guildPattern = regex;
		save();
		return null;
	}

	/**
	 * Validates, applies and persists a new bridge chat colour.
	 *
	 * @return {@code null} on success, otherwise the colour error
	 */
	public String setChatColor(String value) {
		return setHexColor(value, true);
	}

	/**
	 * Validates, applies and persists a new sender-name colour.
	 *
	 * @return {@code null} on success, otherwise the colour error
	 */
	public String setChatNameColor(String value) {
		return setHexColor(value, false);
	}

	private String setHexColor(String value, boolean message) {
		Integer rgb = parseHexColor(value);
		if (rgb == null) {
			return "use a hex colour like #RRGGBB";
		}
		String normalized = String.format("#%06X", rgb);
		if (message) {
			chatColor = normalized;
			cachedChatColor = rgb;
		} else {
			chatNameColor = normalized;
			cachedChatNameColor = rgb;
		}
		save();
		return null;
	}

	/** The configured bridge chat colour, or the default when the stored value is invalid. */
	public int chatColorRgb() {
		if (cachedChatColor < 0) {
			cachedChatColor = rgbOr(chatColor, DEFAULT_CHAT_COLOR);
		}
		return cachedChatColor;
	}

	/** The configured sender-name colour, or the default when the stored value is invalid. */
	public int chatNameColorRgb() {
		if (cachedChatNameColor < 0) {
			cachedChatNameColor = rgbOr(chatNameColor, DEFAULT_CHAT_NAME_COLOR);
		}
		return cachedChatNameColor;
	}

	/** The preview size clamped to a usable percentage, defaulting to 40 for old configs. */
	public int imagePreviewSizePercent() {
		if (imagePreviewSize <= 0) {
			return 40;
		}
		return Math.max(10, Math.min(90, imagePreviewSize));
	}

	private static int rgbOr(String value, String fallback) {
		Integer rgb = parseHexColor(value);
		if (rgb == null) {
			rgb = parseHexColor(fallback);
		}
		return rgb;
	}

	/** Accepts {@code RRGGBB} with an optional leading {@code #}. */
	static Integer parseHexColor(String value) {
		if (value == null) {
			return null;
		}
		String hex = value.trim();
		if (hex.startsWith("#")) {
			hex = hex.substring(1);
		}
		if (hex.length() != 6) {
			return null;
		}
		for (int i = 0; i < hex.length(); i++) {
			if (Character.digit(hex.charAt(i), 16) < 0) {
				return null;
			}
		}
		return Integer.parseInt(hex, 16);
	}

	public void save() {
		try {
			Files.createDirectories(path().getParent());
			try (Writer writer = Files.newBufferedWriter(path())) {
				GSON.toJson(this, writer);
			}
			restrictPermissions(path());
		} catch (IOException e) {
			WynnBridgeClient.LOGGER.warn("Could not write {}", path(), e);
		}
	}

	/** The config holds the bridge token, so keep it readable only by this user where supported. */
	private static void restrictPermissions(Path file) {
		try {
			if (Files.getFileAttributeView(file, PosixFileAttributeView.class) == null) {
				return;
			}
			Set<PosixFilePermission> ownerOnly = PosixFilePermissions.fromString("rw-------");
			Files.setPosixFilePermissions(file, ownerOnly);
		} catch (IOException | UnsupportedOperationException | SecurityException e) {
			WynnBridgeClient.LOGGER.debug("Could not restrict permissions on {}", file, e);
		}
	}

	public Pattern pattern() {
		if (compiledPattern == null) {
			try {
				compiledPattern = Pattern.compile(guildPattern);
			} catch (PatternSyntaxException e) {
				WynnBridgeClient.LOGGER.warn("Invalid guildPattern '{}', falling back to default", guildPattern, e);
				compiledPattern = Pattern.compile("(?i)\\bguild\\b");
			}
		}
		return compiledPattern;
	}

	public boolean isConfigured() {
		return url != null && !url.isBlank() && token != null && !token.isBlank();
	}
}
