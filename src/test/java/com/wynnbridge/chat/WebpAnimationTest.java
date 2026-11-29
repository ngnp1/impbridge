package com.wynnbridge.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import org.junit.jupiter.api.Test;

class WebpAnimationTest {
	@Test
	void parsesAnimationCanvasFrameGeometryTimingAndFlags() throws IOException {
		WebpAnimation.Data animation = WebpAnimation.parse(animatedWebp(), 30);

		assertNotNull(animation);
		assertEquals(3, animation.width());
		assertEquals(2, animation.height());
		assertEquals(0xff112233, animation.backgroundArgb());
		assertEquals(2, animation.frames().size());
		assertEquals(new WebpAnimation.Frame(2, 0, 1, 2, 65, false, true), animation.frames().get(0));
		assertEquals(new WebpAnimation.Frame(0, 0, 3, 2, 70, true, false), animation.frames().get(1));
	}

	@Test
	void respectsFrameLimitAndRejectsInvalidData() throws IOException {
		WebpAnimation.Data animation = WebpAnimation.parse(animatedWebp(), 1);

		assertNotNull(animation);
		assertEquals(1, animation.frames().size());
		assertNull(WebpAnimation.parse(new byte[]{'R', 'I', 'F', 'F'}, 30));
		assertNull(WebpAnimation.parse(staticWebp(), 30));
	}

	private static byte[] animatedWebp() throws IOException {
		ByteArrayOutputStream body = new ByteArrayOutputStream();

		byte[] extendedHeader = new byte[10];
		extendedHeader[0] = 0x02;
		write24(extendedHeader, 4, 2);
		write24(extendedHeader, 7, 1);
		writeChunk(body, "VP8X", extendedHeader);
		writeChunk(body, "ANIM", new byte[]{0x33, 0x22, 0x11, (byte) 0xff, 0, 0});

		byte[] firstFrame = new byte[16];
		write24(firstFrame, 0, 1);
		write24(firstFrame, 3, 0);
		write24(firstFrame, 6, 0);
		write24(firstFrame, 9, 1);
		write24(firstFrame, 12, 65);
		firstFrame[15] = 0x03;
		writeChunk(body, "ANMF", firstFrame);

		byte[] secondFrame = new byte[16];
		write24(secondFrame, 6, 2);
		write24(secondFrame, 9, 1);
		write24(secondFrame, 12, 70);
		writeChunk(body, "ANMF", secondFrame);

		ByteArrayOutputStream file = new ByteArrayOutputStream();
		file.write("RIFF".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
		write32(file, body.size() + 4);
		file.write("WEBP".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
		body.writeTo(file);
		return file.toByteArray();
	}

	private static byte[] staticWebp() throws IOException {
		ByteArrayOutputStream body = new ByteArrayOutputStream();
		writeChunk(body, "VP8X", new byte[10]);
		ByteArrayOutputStream file = new ByteArrayOutputStream();
		file.write("RIFF".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
		write32(file, body.size() + 4);
		file.write("WEBP".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
		body.writeTo(file);
		return file.toByteArray();
	}

	private static void writeChunk(ByteArrayOutputStream out, String type, byte[] data) throws IOException {
		out.write(type.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
		write32(out, data.length);
		out.write(data);
		if ((data.length & 1) != 0) {
			out.write(0);
		}
	}

	private static void write24(byte[] data, int offset, int value) {
		data[offset] = (byte) value;
		data[offset + 1] = (byte) (value >>> 8);
		data[offset + 2] = (byte) (value >>> 16);
	}

	private static void write32(ByteArrayOutputStream out, int value) throws IOException {
		out.write(value);
		out.write(value >>> 8);
		out.write(value >>> 16);
		out.write(value >>> 24);
	}
}
