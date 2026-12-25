package com.wynnbridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JsonFilesTest {
	@TempDir
	Path temporaryDirectory;

	@Test
	void writesValidJsonAndRestrictsPermissionsWhereSupported() throws Exception {
		Path file = temporaryDirectory.resolve("private.json");
		JsonFiles.write(file, new Gson(), Map.of("token", "secret"));

		assertEquals("secret", JsonParser.parseString(Files.readString(file)).getAsJsonObject()
				.get("token").getAsString());
		if (Files.getFileAttributeView(file, PosixFileAttributeView.class) != null) {
			assertEquals(PosixFilePermissions.fromString("rw-------"), Files.getPosixFilePermissions(file));
		}
	}

	@Test
	void atomicallyReplacesExistingJson() throws Exception {
		Path file = temporaryDirectory.resolve("replace.json");
		Files.writeString(file, "old");

		JsonFiles.write(file, new Gson(), Map.of("value", "new"));

		String json = Files.readString(file);
		assertTrue(json.contains("new"));
		try (var files = Files.list(temporaryDirectory)) {
			assertEquals(1, files.count());
		}
	}
}
