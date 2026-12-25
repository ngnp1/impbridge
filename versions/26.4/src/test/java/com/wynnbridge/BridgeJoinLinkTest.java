package com.wynnbridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import org.junit.jupiter.api.Test;

class BridgeJoinLinkTest {
	@Test
	void acceptsTlsLinksForThePinnedEndpoint() {
		assertEquals("secret-token", BridgeEndpoint.tokenFromJoinLink(
				URI.create("wss://bridge.witchcatvivy.com/ws#secret-token")));
		assertEquals("secret-token", BridgeEndpoint.tokenFromJoinLink(
				URI.create("wss://bridge.witchcatvivy.com:443#token=secret-token")));
		assertEquals("secret+token", BridgeEndpoint.tokenFromJoinLink(
				URI.create("wss://bridge.witchcatvivy.com#secret+token")));
	}

	@Test
	void rejectsOtherSchemesHostsAndEndpointDetails() {
		assertNull(BridgeEndpoint.tokenFromJoinLink(URI.create("ws://bridge.witchcatvivy.com/ws#token")));
		assertNull(BridgeEndpoint.tokenFromJoinLink(URI.create("wss://evil.example/ws#token")));
		assertNull(BridgeEndpoint.tokenFromJoinLink(
				URI.create("wss://bridge.witchcatvivy.com.evil.example/ws#token")));
		assertNull(BridgeEndpoint.tokenFromJoinLink(
				URI.create("wss://user@bridge.witchcatvivy.com/ws#token")));
		assertNull(BridgeEndpoint.tokenFromJoinLink(
				URI.create("wss://bridge.witchcatvivy.com:8443/ws#token")));
		assertNull(BridgeEndpoint.tokenFromJoinLink(
				URI.create("wss://bridge.witchcatvivy.com/other#token")));
		assertNull(BridgeEndpoint.tokenFromJoinLink(
				URI.create("wss://bridge.witchcatvivy.com/ws?token=secret#token")));
		assertNull(BridgeEndpoint.tokenFromJoinLink(URI.create("wss://bridge.witchcatvivy.com/ws#")));
		assertNull(BridgeEndpoint.tokenFromJoinLink(
				URI.create("wss://bridge.witchcatvivy.com/ws#%0Asecret")));
	}

	@Test
	void configuredEndpointMustBeTlsPinnedAndCredentialFree() {
		assertEquals("wss", URI.create(BridgeEndpoint.URL).getScheme());
		assertEquals("/ws", URI.create(BridgeEndpoint.URL).getPath());
		assertTrue(BridgeEndpoint.isConfigured(URI.create(BridgeEndpoint.URL)));
		assertFalse(BridgeEndpoint.isConfigured(URI.create("ws://127.0.0.1:8765/ws")));
		assertFalse(BridgeEndpoint.isConfigured(URI.create("wss://evil.example/ws")));
		assertFalse(BridgeEndpoint.isConfigured(URI.create("wss://bridge.witchcatvivy.com/ws#token")));
		assertFalse(BridgeEndpoint.isConfigured(URI.create("wss://bridge.witchcatvivy.com/ws?token=x")));
		assertFalse(BridgeEndpoint.isConfigured(URI.create("wss://bridge.witchcatvivy.com")));
	}
}
