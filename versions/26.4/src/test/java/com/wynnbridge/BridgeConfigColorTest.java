package com.wynnbridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class BridgeConfigColorTest {
	@Test
	void parsesHexWithAndWithoutThePrefix() {
		assertEquals(0xFD4988, BridgeConfig.parseHexColor("#FD4988"));
		assertEquals(0xFD4988, BridgeConfig.parseHexColor("FD4988"));
		assertEquals(0x000000, BridgeConfig.parseHexColor("#000000"));
		assertEquals(0xFFFFFF, BridgeConfig.parseHexColor("ffffff"));
	}

	@Test
	void trimsSurroundingWhitespace() {
		assertEquals(0xCF0042, BridgeConfig.parseHexColor("  #cf0042 "));
	}

	@Test
	void defaultsUseTheOriginalTwoToneColours() {
		BridgeConfig config = new BridgeConfig();

		assertEquals(0xFD4988, config.chatColorRgb());
		assertEquals(0xCF0042, config.chatNameColorRgb());
	}

	@Test
	void invalidStoredColoursFallBackToTheDefaults() {
		BridgeConfig config = new BridgeConfig();
		config.chatColor = "nope";
		config.chatNameColor = "#XYZ";

		assertEquals(0xFD4988, config.chatColorRgb());
		assertEquals(0xCF0042, config.chatNameColorRgb());
	}


	@Test
	void rejectsIncompleteOrNonHexValues() {
		assertNull(BridgeConfig.parseHexColor(null));
		assertNull(BridgeConfig.parseHexColor(""));
		assertNull(BridgeConfig.parseHexColor("#"));
		assertNull(BridgeConfig.parseHexColor("#FD498"));
		assertNull(BridgeConfig.parseHexColor("#FD49888"));
		assertNull(BridgeConfig.parseHexColor("#FD49G8"));
		assertNull(BridgeConfig.parseHexColor("#-D4988"));
	}
}
