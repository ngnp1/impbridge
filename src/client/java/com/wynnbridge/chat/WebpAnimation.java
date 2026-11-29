package com.wynnbridge.chat;

import java.util.ArrayList;
import java.util.List;

/** Reads the bounded animation metadata stored in WebP RIFF chunks. */
final class WebpAnimation {
	record Frame(int x, int y, int width, int height, int delayMs, boolean blend, boolean dispose) {
	}

	record Data(int width, int height, int backgroundArgb, List<Frame> frames) {
	}

	private WebpAnimation() {
	}

	static Data parse(byte[] data, int maxFrames) {
		if (data == null || data.length < 12 || maxFrames <= 0
				|| !ascii(data, 0, "RIFF") || !ascii(data, 8, "WEBP")) {
			return null;
		}

		long riffEndLong = 8L + uint32(data, 4);
		if (riffEndLong > data.length || riffEndLong < 12) {
			return null;
		}
		int riffEnd = (int) riffEndLong;
		int canvasWidth = 0;
		int canvasHeight = 0;
		int backgroundArgb = 0;
		boolean hasAnimation = false;
		List<Frame> frames = new ArrayList<>();

		for (int offset = 12; offset + 8 <= riffEnd;) {
			long chunkSize = uint32(data, offset + 4);
			long bodyLong = offset + 8L;
			long chunkEndLong = bodyLong + chunkSize;
			if (chunkEndLong > riffEnd) {
				return null;
			}
			int body = (int) bodyLong;

			if (ascii(data, offset, "VP8X") && chunkSize >= 10) {
				canvasWidth = uint24(data, body + 4) + 1;
				canvasHeight = uint24(data, body + 7) + 1;
			} else if (ascii(data, offset, "ANIM") && chunkSize >= 6) {
				int blue = data[body] & 0xff;
				int green = data[body + 1] & 0xff;
				int red = data[body + 2] & 0xff;
				int alpha = data[body + 3] & 0xff;
				backgroundArgb = alpha << 24 | red << 16 | green << 8 | blue;
				hasAnimation = true;
			} else if (ascii(data, offset, "ANMF") && chunkSize >= 16) {
				int x = uint24(data, body) * 2;
				int y = uint24(data, body + 3) * 2;
				int width = uint24(data, body + 6) + 1;
				int height = uint24(data, body + 9) + 1;
				int delayMs = uint24(data, body + 12);
				int flags = data[body + 15] & 0xff;
				frames.add(new Frame(x, y, width, height, delayMs,
						(flags & 1) == 0, (flags & 2) != 0));
				if (frames.size() >= maxFrames) {
					break;
				}
			}

			long next = chunkEndLong + (chunkSize & 1L);
			if (next > riffEnd) {
				return null;
			}
			offset = (int) next;
		}

		if (!hasAnimation || canvasWidth <= 0 || canvasHeight <= 0 || frames.isEmpty()) {
			return null;
		}
		for (Frame frame : frames) {
			if (frame.x() + frame.width() > canvasWidth || frame.y() + frame.height() > canvasHeight) {
				return null;
			}
		}
		return new Data(canvasWidth, canvasHeight, backgroundArgb, List.copyOf(frames));
	}

	private static int uint24(byte[] data, int offset) {
		return (data[offset] & 0xff)
				| (data[offset + 1] & 0xff) << 8
				| (data[offset + 2] & 0xff) << 16;
	}

	private static long uint32(byte[] data, int offset) {
		return (data[offset] & 0xffL)
				| (data[offset + 1] & 0xffL) << 8
				| (data[offset + 2] & 0xffL) << 16
				| (data[offset + 3] & 0xffL) << 24;
	}

	private static boolean ascii(byte[] data, int offset, String value) {
		if (offset < 0 || offset + value.length() > data.length) {
			return false;
		}
		for (int i = 0; i < value.length(); i++) {
			if (data[offset + i] != value.charAt(i)) {
				return false;
			}
		}
		return true;
	}
}
