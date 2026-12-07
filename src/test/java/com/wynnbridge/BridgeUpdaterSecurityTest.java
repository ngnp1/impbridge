package com.wynnbridge;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class BridgeUpdaterSecurityTest {
	@Test
	void acceptsOnlyExpectedHttpsReleaseAssets() {
		assertTrue(BridgeUpdater.isTrustedAssetUrl(
				"https://github.com/ngnp1/impbridge/releases/download/v1.2.17/imperial-client-1.2.17.jar",
				"1.2.17"));
		assertFalse(BridgeUpdater.isTrustedAssetUrl(
				"http://github.com/ngnp1/impbridge/releases/download/v1.2.17/imperial-client-1.2.17.jar",
				"1.2.17"));
		assertFalse(BridgeUpdater.isTrustedAssetUrl(
				"https://evil.example/ngnp1/impbridge/releases/download/v1.2.17/imperial-client-1.2.17.jar",
				"1.2.17"));
		assertFalse(BridgeUpdater.isTrustedAssetUrl(
				"https://github.com/ngnp1/impbridge/releases/download/v1.2.18/imperial-client-1.2.18.jar",
				"1.2.17"));
	}

	@Test
	void verifiesGithubSha256Metadata() {
		byte[] content = "hello".getBytes(StandardCharsets.UTF_8);
		assertTrue(BridgeUpdater.matchesSha256(content,
				"sha256:2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824"));
		assertFalse(BridgeUpdater.matchesSha256(content,
				"sha256:0000000000000000000000000000000000000000000000000000000000000000"));
		assertFalse(BridgeUpdater.matchesSha256(content, "sha1:2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824"));
	}
}
