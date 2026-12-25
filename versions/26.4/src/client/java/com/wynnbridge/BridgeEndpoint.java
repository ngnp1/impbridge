package com.wynnbridge;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

/** Validates bridge endpoints and extracts credentials from guild-issued links. */
final class BridgeEndpoint {
	static final String URL = "wss://bridge.witchcatvivy.com/ws";
	private static final String HOST = "bridge.witchcatvivy.com";
	private static final int MAX_TOKEN_LENGTH = 512;

	private BridgeEndpoint() {
	}

	static boolean isConfigured(URI uri) {
		return isEndpoint(uri, false);
	}

	static String tokenFromJoinLink(URI uri) {
		if (!isEndpoint(uri, true)) {
			return null;
		}
		String fragment = uri.getRawFragment();
		if (fragment == null || fragment.isBlank()) {
			return null;
		}

		String token;
		try {
			// A plus in a URI fragment is literal, unlike in a query parameter.
			token = URLDecoder.decode(fragment.replace("+", "%2B"), StandardCharsets.UTF_8);
		} catch (IllegalArgumentException e) {
			return null;
		}
		if (token.startsWith("token=")) {
			token = token.substring("token=".length());
		}
		if (token.isBlank() || token.length() > MAX_TOKEN_LENGTH) {
			return null;
		}
		for (int i = 0; i < token.length(); i++) {
			if (Character.isISOControl(token.charAt(i))) {
				return null;
			}
		}
		return token;
	}

	private static boolean isEndpoint(URI uri, boolean allowFragment) {
		if (uri == null
				|| !"wss".equalsIgnoreCase(uri.getScheme())
				|| uri.getHost() == null
				|| !HOST.equalsIgnoreCase(uri.getHost())
				|| (uri.getPort() != -1 && uri.getPort() != 443)
				|| uri.getUserInfo() != null
				|| uri.getRawQuery() != null
				|| (!allowFragment && uri.getRawFragment() != null)) {
			return false;
		}
		String path = uri.getRawPath();
		if (allowFragment) {
			return path == null || path.isEmpty() || "/ws".equals(path);
		}
		return "/ws".equals(path);
	}
}
