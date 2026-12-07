package com.wynnbridge;

import com.google.gson.Gson;

import java.io.IOException;
import java.io.Writer;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Set;

/** Shared atomic persistence for local bridge data. */
final class JsonFiles {
	private static final Set<PosixFilePermission> OWNER_ONLY = PosixFilePermissions.fromString("rw-------");

	private JsonFiles() {
	}

	static void write(Path file, Gson gson, Object value) throws IOException {
		Path parent = file.toAbsolutePath().getParent();
		Files.createDirectories(parent);
		Path temporary = Files.createTempFile(parent, ".wynnbridge-", ".tmp");
		try {
			restrictPermissions(temporary);
			try (Writer writer = Files.newBufferedWriter(temporary)) {
				gson.toJson(value, writer);
			}
			restrictPermissions(temporary);
			try {
				Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
			}
			restrictPermissions(file);
		} finally {
			Files.deleteIfExists(temporary);
		}
	}

	private static void restrictPermissions(Path file) {
		try {
			if (Files.getFileAttributeView(file, PosixFileAttributeView.class) != null) {
				Files.setPosixFilePermissions(file, OWNER_ONLY);
			}
		} catch (IOException | UnsupportedOperationException | SecurityException ignored) {
			// Some filesystems do not support POSIX permissions; atomic replacement still applies.
		}
	}
}
