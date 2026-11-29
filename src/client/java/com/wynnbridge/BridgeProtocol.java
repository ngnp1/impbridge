package com.wynnbridge;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** Small, defensive decoder for inbound bridge frames. */
final class BridgeProtocol {
	static final int MAX_FRAME_CHARS = 1_048_576;

	record Frame(String operation, JsonObject payload) {
	}

	/** One attachment or sticker URL forwarded by the bot with a chat frame. */
	record Attachment(String url, String name) {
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
