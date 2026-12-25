package com.wynnbridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.google.gson.JsonObject;
import java.util.List;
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
	void parsesStandardDiscordEmbedText() {
		JsonObject payload = BridgeProtocol.parse("""
				{"op":"chat","embeds":[{"title":"Example","description":"Details",
				"url":"https://example.com/page","author":{"name":"Publisher"},
				"fields":[{"name":"Status","value":"Ready"}],"footer":{"text":"Footer"}}]}
				""").payload();
		BridgeProtocol.Embed embed = BridgeProtocol.embeds(payload).get(0);

		assertEquals("Example", embed.title());
		assertEquals("Details", embed.description());
		assertEquals("https://example.com/page", embed.url());
		assertEquals("Publisher", embed.author());
		assertEquals("Status", embed.fields().get(0).name());
		assertEquals("Ready", embed.fields().get(0).value());
		assertEquals("Footer", embed.footer());
	}

	@Test
	void readsOnlyHttpsDiscordCdnImageUrls() {
		String imageUrl = "https://cdn.discordapp.com/attachments/1/2/image.png?ex=abc&hm=def";
		JsonObject payload = BridgeProtocol.parse("""
				{"op":"chat","images":[
				  "%s",
				  "http://cdn.discordapp.com/attachments/1/2/not-secure.png",
				  "https://cdn.discordapp.com.attacker.example/image.png",
				  "https://example.com/image.png"
				]}
				""".formatted(imageUrl)).payload();

		assertEquals(List.of(imageUrl), BridgeProtocol.imageUrls(payload));
	}

	@Test
	void limitsTheNumberOfImageLinks() {
		StringBuilder images = new StringBuilder("{\"op\":\"chat\",\"images\":[");
		for (int i = 0; i < BridgeProtocol.MAX_IMAGE_LINKS + 2; i++) {
			if (i > 0) {
				images.append(',');
			}
			images.append("\"https://cdn.discordapp.com/attachments/1/2/")
					.append(i).append(".png\"");
		}
		images.append("]}");

		assertEquals(BridgeProtocol.MAX_IMAGE_LINKS,
				BridgeProtocol.imageUrls(BridgeProtocol.parse(images.toString()).payload()).size());
	}

	@Test
	void ignoresMalformedOrNonObjectEmbeds() {
		JsonObject payload = BridgeProtocol.parse("{\"op\":\"chat\",\"embeds\":[null,4]}").payload();
		assertEquals(0, BridgeProtocol.embeds(payload).size());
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
