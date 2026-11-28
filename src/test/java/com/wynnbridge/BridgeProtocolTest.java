package com.wynnbridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

class BridgeProtocolTest {
	@Test
	void parsesAnObjectWithAStringOperation() {
		BridgeProtocol.Frame frame = BridgeProtocol.parse("{\"op\":\"chat\",\"author\":\"Alice\"}");

		assertEquals("chat", frame.operation());
		assertEquals("Alice", BridgeProtocol.text(frame.payload(), "author"));
	}

	@Test
	void rejectsMalformedJsonAndNonObjectPayloads() {
		assertNull(BridgeProtocol.parse("{"));
		assertNull(BridgeProtocol.parse("null"));
		assertNull(BridgeProtocol.parse("[1,2,3]"));
		assertNull(BridgeProtocol.parse("\"chat\""));
	}

	@Test
	void rejectsMissingBlankOrNonStringOperations() {
		assertNull(BridgeProtocol.parse("{}"));
		assertNull(BridgeProtocol.parse("{\"op\":\" \"}"));
		assertNull(BridgeProtocol.parse("{\"op\":7}"));
		assertNull(BridgeProtocol.parse("{\"op\":{}}"));
	}

	@Test
	void rejectsOversizedFramesBeforeParsing() {
		assertNull(BridgeProtocol.parse(" ".repeat(BridgeProtocol.MAX_FRAME_CHARS + 1)));
	}

	@Test
	void readsOnlyStringFields() {
		JsonObject payload = new JsonObject();
		payload.addProperty("string", "value");
		payload.addProperty("number", 5);
		payload.addProperty("boolean", true);

		assertEquals("value", BridgeProtocol.text(payload, "string"));
		assertEquals("", BridgeProtocol.text(payload, "number"));
		assertEquals("", BridgeProtocol.text(payload, "boolean"));
		assertEquals("", BridgeProtocol.text(payload, "missing"));
	}
}
