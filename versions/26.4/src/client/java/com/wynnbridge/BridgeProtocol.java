package com.wynnbridge;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

/** Small, defensive decoder for inbound bridge frames. */
final class BridgeProtocol {
	static final int MAX_FRAME_CHARS = 65_536;
	static final int MAX_IMAGE_LINKS = 10;
	private static final int MAX_IMAGE_URL_CHARS = 2_048;
	private static final String DISCORD_IMAGE_CDN_HOST = "cdn.discordapp.com";

	record Frame(String operation, JsonObject payload) {
	}

	record EmbedField(String name, String value) {
	}

	/** Textual Discord embed data, excluding media previews. */
	record Embed(String title, String description, String url, String author, List<EmbedField> fields,
			String footer) {
	}

	private BridgeProtocol() {
	}

	/** Returns {@code null} when a frame is oversized, malformed, or lacks a string operation. */
	static Frame parse(String raw) {
		if (raw == null || raw.length() > MAX_FRAME_CHARS) {
			return null;
		}

		try {
			JsonElement parsed = JsonParser.parseString(raw);
			if (!parsed.isJsonObject()) {
				return null;
			}

			JsonObject payload = parsed.getAsJsonObject();
			String operation = text(payload, "op");
			return operation.isBlank() ? null : new Frame(operation, payload);
		} catch (RuntimeException e) {
			return null;
		}
	}

	/** Reads a bounded number of validated Discord image attachment URLs from a chat frame. */
	static List<String> imageUrls(JsonObject payload) {
		if (payload == null || !payload.has("images") || !payload.get("images").isJsonArray()) {
			return List.of();
		}

		List<String> urls = new ArrayList<>();
		for (JsonElement element : payload.getAsJsonArray("images")) {
			if (urls.size() >= MAX_IMAGE_LINKS) {
				break;
			}
			if (element != null && element.isJsonPrimitive()
					&& element.getAsJsonPrimitive().isString()) {
				String url = element.getAsString();
				if (url.length() <= MAX_IMAGE_URL_CHARS && isDiscordImageUrl(url)) {
					urls.add(url);
				}
			}
		}
		return List.copyOf(urls);
	}

	static boolean isDiscordImageUrl(String value) {
		if (value == null || value.length() > MAX_IMAGE_URL_CHARS) {
			return false;
		}
		try {
			URI uri = URI.create(value);
			return "https".equalsIgnoreCase(uri.getScheme())
					&& DISCORD_IMAGE_CDN_HOST.equalsIgnoreCase(uri.getHost())
					&& uri.getRawUserInfo() == null
					&& (uri.getPort() == -1 || uri.getPort() == 443)
					&& uri.getRawFragment() == null;
		} catch (IllegalArgumentException e) {
			return false;
		}
	}

	/** Reads a bounded number of standard Discord embeds from a chat frame. */
	static List<Embed> embeds(JsonObject payload) {
		if (payload == null || !payload.has("embeds") || !payload.get("embeds").isJsonArray()) {
			return List.of();
		}
		List<Embed> embeds = new ArrayList<>();
		for (JsonElement element : payload.getAsJsonArray("embeds")) {
			if (embeds.size() >= 4) {
				break;
			}
			if (element == null || !element.isJsonObject()) {
				continue;
			}
			JsonObject object = element.getAsJsonObject();
			String author = object.has("author") && object.get("author").isJsonObject()
					? text(object.getAsJsonObject("author"), "name") : "";
			String footer = object.has("footer") && object.get("footer").isJsonObject()
					? text(object.getAsJsonObject("footer"), "text") : "";
			List<EmbedField> fields = new ArrayList<>();
			if (object.has("fields") && object.get("fields").isJsonArray()) {
				for (JsonElement fieldElement : object.getAsJsonArray("fields")) {
					if (fields.size() >= 10) {
						break;
					}
					if (fieldElement != null && fieldElement.isJsonObject()) {
						JsonObject field = fieldElement.getAsJsonObject();
						String name = text(field, "name");
						String value = text(field, "value");
						if (!name.isEmpty() || !value.isEmpty()) {
							fields.add(new EmbedField(name, value));
						}
					}
				}
			}
			embeds.add(new Embed(text(object, "title"), text(object, "description"), text(object, "url"),
					author, List.copyOf(fields), footer));
		}
		return List.copyOf(embeds);
	}

	/** Reads only JSON strings; absent fields and values of other types become empty. */
	static String text(JsonObject payload, String key) {
		if (payload == null || !payload.has(key)) {
			return "";
		}
		JsonElement value = payload.get(key);
		if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
			return "";
		}
		return value.getAsString();
	}
}
