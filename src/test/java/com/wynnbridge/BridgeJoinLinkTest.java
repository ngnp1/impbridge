package com.wynnbridge;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import org.junit.jupiter.api.Test;

class BridgeJoinLinkTest {
	@Test
	void acceptsOnlyTlsLinksForThePublicBridgeEndpoint() {
		assertTrue(BridgeSocket.isValidJoinLink(URI.create("wss://bridge.witchcatvivy.com/ws#secret-token")));
		assertTrue(BridgeSocket.isValidJoinLink(URI.create("wss://bridge.witchcatvivy.com:443#token=secret-token")));
	}

	@Test
	void rejectsOtherSchemesHostsAndEndpointDetails() {
		assertFalse(BridgeSocket.isValidJoinLink(URI.create("ws://bridge.witchcatvivy.com/ws#token")));
		assertFalse(BridgeSocket.isValidJoinLink(URI.create("wss://evil.example/ws#token")));
		assertFalse(BridgeSocket.isValidJoinLink(URI.create("wss://bridge.witchcatvivy.com.evil.example/ws#token")));
		assertFalse(BridgeSocket.isValidJoinLink(URI.create("wss://user@bridge.witchcatvivy.com/ws#token")));
		assertFalse(BridgeSocket.isValidJoinLink(URI.create("wss://bridge.witchcatvivy.com:8443/ws#token")));
		assertFalse(BridgeSocket.isValidJoinLink(URI.create("wss://bridge.witchcatvivy.com/other#token")));
		assertFalse(BridgeSocket.isValidJoinLink(URI.create("wss://bridge.witchcatvivy.com/ws?token=secret")));
		assertFalse(BridgeSocket.isValidJoinLink(URI.create("wss://bridge.witchcatvivy.com/ws#")));
	}
}
