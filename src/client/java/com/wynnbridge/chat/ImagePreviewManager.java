package com.wynnbridge.chat;

import com.wynnbridge.WynnBridgeClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.spi.IIORegistry;
import javax.imageio.spi.IIOServiceProvider;
import javax.imageio.stream.ImageInputStream;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Downloads and decodes image/GIF links for the chat hover preview.
 *
 * <p>Only direct HTTPS image links on the hosts listed in {@link ImageLinks} are
 * ever fetched, and only after the player hovers their label. Downloads and
 * decoding happen on a daemon worker; textures are created and released on the
 * client thread. Animated GIFs are composited frame by frame (honouring the GIF
 * disposal modes) and played from wall-clock time, so no tick handler is needed.
 */
public final class ImagePreviewManager {
	public static final String HOVER_MARKER = "[WYNNBRIDGE_IMG]";

	private static final int CONNECT_TIMEOUT_MS = 10_000;
	private static final int READ_TIMEOUT_MS = 10_000;
	private static final long MAX_IMAGE_BYTES = 12L * 1024 * 1024;
	private static final int MAX_ANIMATION_FRAMES = 30;
	private static final int MAX_DIMENSION = 320;
	private static final int DEFAULT_FRAME_DELAY_MS = 100;
	private static final int MAX_CACHED = 8;
	private static final String BROWSER_UA =
			"Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
					+ "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36";

	static {
		// Fabric's classloader hides bundled ImageIO SPIs from the default scan.
		registerImageIoPlugin("com.twelvemonkeys.imageio.plugins.webp.WebPImageReaderSpi");
		registerImageIoPlugin("com.twelvemonkeys.imageio.plugins.jpeg.JPEGImageReaderSpi");
	}

	private static void registerImageIoPlugin(String className) {
		try {
			Object provider = Class.forName(className).getDeclaredConstructor().newInstance();
			IIORegistry.getDefaultInstance().registerServiceProvider((IIOServiceProvider) provider);
		} catch (ReflectiveOperationException | LinkageError | ClassCastException e) {
			WynnBridgeClient.LOGGER.debug("ImageIO plugin {} unavailable: {}", className, e.toString());
		}
	}

	private static final HttpClient HTTP = HttpClient.newBuilder()
			.connectTimeout(Duration.ofMillis(CONNECT_TIMEOUT_MS))
			.followRedirects(HttpClient.Redirect.NEVER)
			.build();

	private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(runnable -> {
		Thread thread = new Thread(runnable, "wynnbridge-image");
		thread.setDaemon(true);
		return thread;
	});

	private static final AtomicLong NEXT_TEXTURE_ID = new AtomicLong();
	private static final AtomicLong GENERATION = new AtomicLong();

	private enum State {
		DOWNLOADING, LOADED, ERROR
	}

	private record Frames(NativeImage[] images, int[] delaysMs) {
		void close() {
			if (images != null) {
				for (NativeImage image : images) {
					if (image != null) {
						try {
							image.close();
						} catch (RuntimeException ignored) {
							// already released
						}
					}
				}
			}
		}
	}

	private static final Map<String, State> states = new ConcurrentHashMap<>();
	private static final Map<String, Frames> pending = new ConcurrentHashMap<>();
	private static final Map<String, Identifier[]> textures = new ConcurrentHashMap<>();
	private static final Map<String, int[]> delays = new ConcurrentHashMap<>();
	private static final Map<String, int[]> sizes = new ConcurrentHashMap<>();
	private static final ConcurrentLinkedDeque<String> loadOrder = new ConcurrentLinkedDeque<>();
	private static final ConcurrentLinkedDeque<String> pendingOrder = new ConcurrentLinkedDeque<>();

	private ImagePreviewManager() {
	}

	public static boolean isPreviewable(String url) {
		return ImageLinks.isPreviewable(url);
	}

	public static int getWidth(String url) {
		State state = states.get(url);
		if (state == State.LOADED) {
			return renderSize(url)[0];
		}
		if (state == State.DOWNLOADING || state == State.ERROR) {
			return 100;
		}
		return 0;
	}

	public static int getHeight(String url) {
		State state = states.get(url);
		if (state == State.LOADED) {
			return renderSize(url)[1];
		}
		if (state == State.DOWNLOADING || state == State.ERROR) {
			return 16;
		}
		return 0;
	}

	public static void renderPreview(DrawContext context, String url, int x, int y) {
		State state = prepareTexture(url);
		MinecraftClient client = MinecraftClient.getInstance();
		if (state == State.LOADED) {
			Identifier[] ids = textures.get(url);
			if (ids != null && ids.length > 0) {
				int[] size = renderSize(url);
				int[] source = sizes.getOrDefault(url, size);
				Identifier id = ids[currentFrameIndex(url, ids.length)];
				// drawGuiTexture expects a GUI-atlas sprite; dynamic textures must use drawTexture.
				context.drawTexture(RenderPipelines.GUI_TEXTURED, id, x, y, 0.0f, 0.0f,
						size[0], size[1], source[0], source[1], source[0], source[1], 0xFFFFFFFF);
			}
		} else if (state == State.DOWNLOADING) {
			context.drawTextWithShadow(client.textRenderer,
					net.minecraft.text.Text.literal("Loading image..."), x, y, 0xFFAAAAAA);
		} else {
			context.drawTextWithShadow(client.textRenderer,
					net.minecraft.text.Text.literal("Failed to load image"), x, y, 0xFFFF5555);
		}
	}

	public static void clear() {
		GENERATION.incrementAndGet();
		MinecraftClient client = MinecraftClient.getInstance();
		if (!client.isOnThread()) {
			client.execute(ImagePreviewManager::clear);
			return;
		}
		for (String url : new ArrayList<>(pending.keySet())) {
			Frames frames = pending.remove(url);
			if (frames != null) {
				frames.close();
			}
		}
		pendingOrder.clear();
		for (Identifier[] ids : textures.values()) {
			if (ids != null) {
				for (Identifier id : ids) {
					client.getTextureManager().destroyTexture(id);
				}
			}
		}
		textures.clear();
		states.clear();
		sizes.clear();
		delays.clear();
		loadOrder.clear();
	}

	private static State prepareTexture(String url) {
		if (!ImageLinks.isPreviewable(url)) {
			states.put(url, State.ERROR);
			return State.ERROR;
		}

		State state = states.get(url);
		if (state == null) {
			State previous = states.putIfAbsent(url, State.DOWNLOADING);
			if (previous == null) {
				startDownload(url);
				state = State.DOWNLOADING;
			} else {
				state = previous;
			}
		}

		if (state == State.DOWNLOADING) {
			Frames frames = pending.remove(url);
			if (frames != null) {
				pendingOrder.remove(url);
				registerTextures(url, frames);
				state = states.getOrDefault(url, State.ERROR);
			}
		}
		return state;
	}

	private static void startDownload(String url) {
		long generation = GENERATION.get();
		WORKER.submit(() -> {
			try {
				Frames frames = download(url);
				if (frames == null) {
					states.put(url, State.ERROR);
					return;
				}
				if (generation != GENERATION.get() || states.get(url) != State.DOWNLOADING) {
					frames.close();
					return;
				}
				Frames old = pending.put(url, frames);
				if (old != null) {
					old.close();
				}
				pendingOrder.addLast(url);
				trimPending();
			} catch (Exception e) {
				if (e instanceof HttpStatusException status && status.status == 404 && isDiscordCdn(url)) {
					String cause = hasDiscordSignature(url)
							? "the attachment may have been deleted or its signature expired"
							: "the URL has no Discord signature; ensure the bridge preserves the original URL query string, "
									+ "or check whether the attachment was deleted";
					WynnBridgeClient.LOGGER.warn("Discord image preview ended with HTTP 404 after trying both CDN hosts "
							+ "for {} {} (signed={}): {}", hostOf(url), pathOf(url), hasDiscordSignature(url), cause);
				} else {
					WynnBridgeClient.LOGGER.warn("Could not load image preview from {} {} (signed={})",
							hostOf(url), pathOf(url), hasDiscordSignature(url), e);
				}
				states.put(url, State.ERROR);
			}
		});
	}

	private static final class HttpStatusException extends IOException {
		private final int status;

		HttpStatusException(int status) {
			super("HTTP " + status);
			this.status = status;
		}
	}

	private static Frames download(String url) throws IOException, InterruptedException {
		IOException failure = null;
		for (String candidate : candidateUrls(url)) {
			try {
				return downloadOnce(candidate);
			} catch (HttpStatusException e) {
				if (e.status != 403 && e.status != 404) {
					throw e;
				}
				failure = e;
			} catch (IOException e) {
				failure = e;
			}
		}
		throw failure != null ? failure : new IOException("no usable image URL");
	}

	private static Frames downloadOnce(String url) throws IOException, InterruptedException {
		HttpRequest request = HttpRequest.newBuilder(URI.create(url))
				.timeout(Duration.ofMillis(READ_TIMEOUT_MS))
				.header("User-Agent", BROWSER_UA)
				.header("Accept", "image/*,*/*;q=0.8")
				.GET()
				.build();

		HttpResponse<InputStream> response = HTTP.send(request, HttpResponse.BodyHandlers.ofInputStream());
		if (response.statusCode() != 200) {
			response.body().close();
			throw new HttpStatusException(response.statusCode());
		}
		long declared = response.headers().firstValueAsLong("content-length").orElse(-1L);
		if (declared > MAX_IMAGE_BYTES) {
			response.body().close();
			throw new IOException("image exceeds the preview size limit");
		}

		try (InputStream input = response.body()) {
			byte[] data = readBounded(input, MAX_IMAGE_BYTES);
			return decode(data);
		}
	}

	/**
	 * Discord serves the same object from cdn.discordapp.com and media.discordapp.net.
	 * If one host 404s (for example a message whose direct URL expired), try the other
	 * host before giving up.
	 */
	private static ArrayList<String> candidateUrls(String url) {
		ArrayList<String> candidates = new ArrayList<>(2);
		candidates.add(url);
		try {
			URI uri = URI.create(url);
			String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
			if ("cdn.discordapp.com".equals(host)) {
				candidates.add(swapHost(uri, "media.discordapp.net"));
			} else if ("media.discordapp.net".equals(host)) {
				candidates.add(swapHost(uri, "cdn.discordapp.com"));
			}
		} catch (IllegalArgumentException ignored) {
			// Keep the original candidate only.
		}
		return candidates;
	}

	private static String swapHost(URI uri, String host) {
		String userInfo = uri.getRawUserInfo();
		String authority = (userInfo == null ? "" : userInfo + "@") + host
				+ (uri.getPort() == -1 ? "" : ":" + uri.getPort());
		return uri.getScheme() + "://" + authority
				+ (uri.getRawPath() == null ? "" : uri.getRawPath())
				+ (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery())
				+ (uri.getRawFragment() == null ? "" : "#" + uri.getRawFragment());
	}

	private static byte[] readBounded(InputStream input, long limit) throws IOException {
		ByteArrayOutputStream buffer = new ByteArrayOutputStream();
		byte[] chunk = new byte[16 * 1024];
		long total = 0;
		int read;
		while ((read = input.read(chunk)) != -1) {
			total += read;
			if (total > limit) {
				throw new IOException("image exceeds the preview size limit");
			}
			buffer.write(chunk, 0, read);
		}
		return buffer.toByteArray();
	}

	private static Frames decode(byte[] data) throws IOException {
		if (isGif(data)) {
			Frames animated = decodeGif(data);
			if (animated != null) {
				return animated;
			}
		}
		Frames animatedWebp = decodeAnimatedWebp(data);
		if (animatedWebp != null) {
			return animatedWebp;
		}

		try {
			NativeImage image = NativeImage.read(data);
			return new Frames(new NativeImage[]{scale(image)}, new int[]{0});
		} catch (IOException | RuntimeException ignored) {
			// NativeImage's byte[] reader is PNG-only; ImageIO handles JPEG/GIF/etc.
		}

		BufferedImage frame = decodeWithImageIo(data);
		if (frame == null) {
			throw new IOException("no decoder could read the image");
		}
		return new Frames(new NativeImage[]{toNativeImage(downscale(frame))}, new int[]{0});
	}

	private static Frames decodeAnimatedWebp(byte[] data) {
		WebpAnimation.Data animation = WebpAnimation.parse(data, MAX_ANIMATION_FRAMES);
		if (animation == null || animation.frames().size() <= 1
				|| animation.width() > MAX_DIMENSION * 8 || animation.height() > MAX_DIMENSION * 8) {
			return null;
		}

		try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
			if (input == null) {
				return null;
			}
			Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName("webp");
			if (!readers.hasNext()) {
				return null;
			}
			ImageReader reader = readers.next();
			try {
				reader.setInput(input, false, false);
				int frameCount = Math.min(animation.frames().size(),
						Math.min(reader.getNumImages(true), MAX_ANIMATION_FRAMES));
				if (frameCount <= 1) {
					return null;
				}

				BufferedImage canvas = new BufferedImage(animation.width(), animation.height(),
						BufferedImage.TYPE_INT_ARGB);
				fillCanvas(canvas, animation.backgroundArgb(), 0, 0, canvas.getWidth(), canvas.getHeight());
				NativeImage[] images = new NativeImage[frameCount];
				int[] delaysMs = new int[frameCount];
				WebpAnimation.Frame previous = null;
				try {
					for (int i = 0; i < frameCount; i++) {
						if (previous != null && previous.dispose()) {
							fillCanvas(canvas, animation.backgroundArgb(), previous.x(), previous.y(),
									previous.width(), previous.height());
						}

						WebpAnimation.Frame frameInfo = animation.frames().get(i);
						BufferedImage patch = reader.read(i);
						if (patch.getWidth() != frameInfo.width() || patch.getHeight() != frameInfo.height()) {
							throw new IOException("WebP animation frame dimensions do not match its frame header");
						}
						Graphics2D graphics = canvas.createGraphics();
						graphics.setComposite(frameInfo.blend() ? AlphaComposite.SrcOver : AlphaComposite.Src);
						graphics.drawImage(patch, frameInfo.x(), frameInfo.y(), null);
						graphics.dispose();

						images[i] = toNativeImage(downscale(canvas));
						delaysMs[i] = frameInfo.delayMs() <= 0 ? DEFAULT_FRAME_DELAY_MS : frameInfo.delayMs();
						previous = frameInfo;
					}
					return new Frames(images, delaysMs);
				} catch (Exception e) {
					closeImages(images);
					throw e;
				}
			} finally {
				reader.dispose();
			}
		} catch (Exception e) {
			WynnBridgeClient.LOGGER.debug("Animated WebP decode failed: {}", e.toString());
			return null;
		}
	}

	private static void fillCanvas(BufferedImage canvas, int argb, int x, int y, int width, int height) {
		Graphics2D graphics = canvas.createGraphics();
		graphics.setComposite(AlphaComposite.Src);
		graphics.setColor(new Color(argb, true));
		graphics.fillRect(x, y, width, height);
		graphics.dispose();
	}

	private static void closeImages(NativeImage[] images) {
		for (NativeImage image : images) {
			if (image != null) {
				try {
					image.close();
				} catch (RuntimeException ignored) {
					// already released
				}
			}
		}
	}

	private static boolean isGif(byte[] data) {
		return data.length >= 6
				&& data[0] == 'G' && data[1] == 'I' && data[2] == 'F'
				&& data[3] == '8'
				&& (data[4] == '7' || data[4] == '9')
				&& data[5] == 'a';
	}

	/**
	 * Decode every frame of an animated GIF, compositing the per-frame patches
	 * onto a full canvas exactly as a browser does. Returns {@code null} for a
	 * single-frame GIF or a decode failure so the caller can use the static path.
	 */
	private static Frames decodeGif(byte[] data) {
		try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
			if (input == null) {
				return null;
			}
			Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName("gif");
			if (!readers.hasNext()) {
				return null;
			}
			ImageReader reader = readers.next();
			try {
				reader.setInput(input, false, false);
				int frameCount = Math.min(reader.getNumImages(true), MAX_ANIMATION_FRAMES);
				if (frameCount <= 1) {
					return null;
				}

				int[] canvasSize = logicalScreenSize(reader);
				BufferedImage canvas = null;
				BufferedImage disposeSnapshot = null;
				int[] previousRect = null;
				String previousDisposal = "none";

				NativeImage[] images = new NativeImage[frameCount];
				int[] delaysMs = new int[frameCount];
				try {
					for (int i = 0; i < frameCount; i++) {
						BufferedImage patch = reader.read(i);
						IIOMetadata metadata = reader.getImageMetadata(i);
						int[] rect = frameRect(metadata, patch);
						String disposal = disposalMethod(metadata);

						if (canvas == null) {
							int width = canvasSize[0] > 0 ? canvasSize[0] : patch.getWidth();
							int height = canvasSize[1] > 0 ? canvasSize[1] : patch.getHeight();
							canvas = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
						} else {
							applyDisposal(canvas, disposeSnapshot, previousRect, previousDisposal);
						}

						if ("restoreToPrevious".equals(disposal)) {
							disposeSnapshot = copyImage(canvas);
						}

						Graphics2D graphics = canvas.createGraphics();
						graphics.drawImage(patch, rect[0], rect[1], null);
						graphics.dispose();

						images[i] = toNativeImage(downscale(canvas));
						delaysMs[i] = frameDelayMs(metadata);
						previousRect = rect;
						previousDisposal = disposal;
					}
					return new Frames(images, delaysMs);
				} catch (Exception e) {
					for (NativeImage image : images) {
						if (image != null) {
							try {
								image.close();
							} catch (RuntimeException ignored) {
								// already released
							}
						}
					}
					throw e;
				}
			} finally {
				reader.dispose();
			}
		} catch (Exception e) {
			WynnBridgeClient.LOGGER.debug("Animated GIF decode failed: {}", e.toString());
			return null;
		}
	}

	private static void applyDisposal(BufferedImage canvas, BufferedImage snapshot,
			int[] rect, String disposal) {
		if (rect == null) {
			return;
		}
		if ("restoreToBackgroundColor".equals(disposal)) {
			Graphics2D graphics = canvas.createGraphics();
			graphics.setComposite(java.awt.AlphaComposite.Clear);
			graphics.fillRect(rect[0], rect[1], rect[2], rect[3]);
			graphics.dispose();
		} else if ("restoreToPrevious".equals(disposal) && snapshot != null) {
			Graphics2D graphics = canvas.createGraphics();
			graphics.setComposite(java.awt.AlphaComposite.Src);
			graphics.drawImage(snapshot, 0, 0, null);
			graphics.dispose();
		}
	}

	private static BufferedImage copyImage(BufferedImage source) {
		BufferedImage copy = new BufferedImage(source.getWidth(), source.getHeight(),
				BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = copy.createGraphics();
		graphics.setComposite(java.awt.AlphaComposite.Src);
		graphics.drawImage(source, 0, 0, null);
		graphics.dispose();
		return copy;
	}

	private static int[] logicalScreenSize(ImageReader reader) {
		try {
			IIOMetadata metadata = reader.getStreamMetadata();
			if (metadata == null) {
				return new int[]{0, 0};
			}
			Node root = metadata.getAsTree(metadata.getNativeMetadataFormatName());
			NodeList children = root.getChildNodes();
			for (int i = 0; i < children.getLength(); i++) {
				Node node = children.item(i);
				if ("LogicalScreenDescriptor".equals(node.getNodeName())) {
					NamedNodeMap attributes = node.getAttributes();
					int width = Integer.parseInt(attributes.getNamedItem("logicalScreenWidth").getNodeValue());
					int height = Integer.parseInt(attributes.getNamedItem("logicalScreenHeight").getNodeValue());
					return new int[]{width, height};
				}
			}
		} catch (Exception ignored) {
			// fall back to the first frame's size
		}
		return new int[]{0, 0};
	}

	private static int[] frameRect(IIOMetadata metadata, BufferedImage patch) {
		Node node = siblingNode(metadata, "ImageDescriptor");
		if (node != null) {
			NamedNodeMap attributes = node.getAttributes();
			try {
				int left = Integer.parseInt(attributes.getNamedItem("imageLeftPosition").getNodeValue());
				int top = Integer.parseInt(attributes.getNamedItem("imageTopPosition").getNodeValue());
				return new int[]{left, top, patch.getWidth(), patch.getHeight()};
			} catch (Exception ignored) {
				// fall through to the origin
			}
		}
		return new int[]{0, 0, patch.getWidth(), patch.getHeight()};
	}

	private static String disposalMethod(IIOMetadata metadata) {
		Node node = siblingNode(metadata, "GraphicControlExtension");
		if (node != null) {
			Node attribute = node.getAttributes().getNamedItem("disposalMethod");
			if (attribute != null) {
				return attribute.getNodeValue();
			}
		}
		return "none";
	}

	private static int frameDelayMs(IIOMetadata metadata) {
		Node node = siblingNode(metadata, "GraphicControlExtension");
		if (node != null) {
			Node attribute = node.getAttributes().getNamedItem("delayTime");
			if (attribute != null) {
				try {
					int centiseconds = Integer.parseInt(attribute.getNodeValue());
					return centiseconds <= 0 ? DEFAULT_FRAME_DELAY_MS : centiseconds * 10;
				} catch (NumberFormatException ignored) {
					// use the default
				}
			}
		}
		return DEFAULT_FRAME_DELAY_MS;
	}

	private static Node siblingNode(IIOMetadata metadata, String name) {
		try {
			Node root = metadata.getAsTree(metadata.getNativeMetadataFormatName());
			NodeList children = root.getChildNodes();
			for (int i = 0; i < children.getLength(); i++) {
				Node node = children.item(i);
				if (name.equals(node.getNodeName())) {
					return node;
				}
			}
		} catch (Exception ignored) {
			// no metadata
		}
		return null;
	}

	private static BufferedImage decodeWithImageIo(byte[] data) throws IOException {
		try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
			if (input == null) {
				return null;
			}
			Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
			while (readers.hasNext()) {
				ImageReader reader = readers.next();
				try {
					input.seek(0);
					reader.setInput(input, true, true);
					return reader.read(0);
				} catch (Exception ignored) {
					// try the next reader
				} finally {
					reader.dispose();
				}
			}
		}
		return null;
	}

	private static BufferedImage downscale(BufferedImage source) {
		int max = Math.max(source.getWidth(), source.getHeight());
		if (max <= MAX_DIMENSION) {
			return source;
		}
		float scale = (float) MAX_DIMENSION / max;
		int width = Math.max(1, Math.round(source.getWidth() * scale));
		int height = Math.max(1, Math.round(source.getHeight() * scale));
		BufferedImage resized = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = resized.createGraphics();
		graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
				RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		graphics.drawImage(source, 0, 0, width, height, null);
		graphics.dispose();
		return resized;
	}

	private static NativeImage scale(NativeImage source) {
		int max = Math.max(source.getWidth(), source.getHeight());
		if (max <= MAX_DIMENSION) {
			return source;
		}
		float scale = (float) MAX_DIMENSION / max;
		int width = Math.max(1, Math.round(source.getWidth() * scale));
		int height = Math.max(1, Math.round(source.getHeight() * scale));
		NativeImage resized = new NativeImage(width, height, false);
		for (int y = 0; y < height; y++) {
			int sourceY = y * source.getHeight() / height;
			for (int x = 0; x < width; x++) {
				int sourceX = x * source.getWidth() / width;
				resized.setColorArgb(x, y, source.getColorArgb(sourceX, sourceY));
			}
		}
		source.close();
		return resized;
	}

	private static NativeImage toNativeImage(BufferedImage frame) throws IOException {
		ByteArrayOutputStream png = new ByteArrayOutputStream();
		ImageIO.write(frame, "png", png);
		return NativeImage.read(png.toByteArray());
	}

	private static void registerTextures(String url, Frames frames) {
		Identifier[] ids = new Identifier[frames.images.length];
		int width = frames.images[0].getWidth();
		int height = frames.images[0].getHeight();
		try {
			for (int i = 0; i < frames.images.length; i++) {
				NativeImage image = frames.images[i];
				frames.images[i] = null;
				Identifier id = Identifier.of("wynnbridge",
						"preview_" + NEXT_TEXTURE_ID.incrementAndGet() + "_" + i);
				MinecraftClient.getInstance().getTextureManager().registerTexture(id,
						new NativeImageBackedTexture(() -> "wynnbridge preview", image));
				ids[i] = id;
			}
			textures.put(url, ids);
			delays.put(url, frames.delaysMs);
			sizes.put(url, new int[]{width, height});
			states.put(url, State.LOADED);
			loadOrder.addLast(url);
			trimLoaded(url);
		} catch (RuntimeException e) {
			for (Identifier id : ids) {
				if (id != null) {
					MinecraftClient.getInstance().getTextureManager().destroyTexture(id);
				}
			}
			frames.close();
			states.put(url, State.ERROR);
			WynnBridgeClient.LOGGER.warn("Could not register image preview from {}", hostOf(url), e);
		}
	}

	private static void trimLoaded(String current) {
		while (loadOrder.size() > MAX_CACHED) {
			String oldest = loadOrder.pollFirst();
			if (oldest == null || oldest.equals(current)) {
				break;
			}
			evict(oldest);
		}
	}

	private static void trimPending() {
		while (pendingOrder.size() > MAX_CACHED) {
			String oldest = pendingOrder.pollFirst();
			if (oldest == null) {
				return;
			}
			Frames frames = pending.remove(oldest);
			if (frames != null) {
				frames.close();
			}
			states.remove(oldest);
		}
	}

	private static void evict(String url) {
		states.remove(url);
		sizes.remove(url);
		delays.remove(url);
		pendingOrder.remove(url);
		Frames frames = pending.remove(url);
		if (frames != null) {
			frames.close();
		}
		Identifier[] ids = textures.remove(url);
		if (ids != null) {
			for (Identifier id : ids) {
				MinecraftClient.getInstance().getTextureManager().destroyTexture(id);
			}
		}
	}

	private static int[] renderSize(String url) {
		int[] size = sizes.get(url);
		if (size == null || size[0] <= 0 || size[1] <= 0) {
			return new int[]{100, 16};
		}
		int percent = WynnBridgeClient.config().imagePreviewSizePercent();
		MinecraftClient client = MinecraftClient.getInstance();
		int maxWidth = Math.max(1, client.getWindow().getScaledWidth() * percent / 100);
		int maxHeight = Math.max(1, client.getWindow().getScaledHeight() * percent / 100);
		float scale = 1.0f;
		if (size[0] > maxWidth || size[1] > maxHeight) {
			scale = Math.min((float) maxWidth / size[0], (float) maxHeight / size[1]);
		}
		return new int[]{
				Math.max(1, (int) (size[0] * scale)),
				Math.max(1, (int) (size[1] * scale))
		};
	}

	private static int currentFrameIndex(String url, int frameCount) {
		if (frameCount <= 1) {
			return 0;
		}
		int[] frameDelays = delays.get(url);
		if (frameDelays == null || frameDelays.length != frameCount) {
			return 0;
		}
		int total = 0;
		for (int delay : frameDelays) {
			total += delay;
		}
		if (total <= 0) {
			return 0;
		}
		long elapsed = System.currentTimeMillis() % total;
		int accumulated = 0;
		for (int i = 0; i < frameDelays.length; i++) {
			accumulated += frameDelays[i];
			if (elapsed < accumulated) {
				return i;
			}
		}
		return frameDelays.length - 1;
	}

	/** Host only, so a failed download cannot put a signed URL in the log. */
	private static String hostOf(String url) {
		try {
			String host = URI.create(url).getHost();
			return host == null ? "unknown host" : host;
		} catch (IllegalArgumentException e) {
			return "invalid url";
		}
	}

	private static String pathOf(String url) {
		try {
			String path = URI.create(url).getPath();
			return path == null ? "" : path;
		} catch (IllegalArgumentException e) {
			return "";
		}
	}

	private static boolean isDiscordCdn(String url) {
		String host = hostOf(url);
		return "cdn.discordapp.com".equals(host) || "media.discordapp.net".equals(host);
	}

	private static boolean hasDiscordSignature(String url) {
		try {
			String query = URI.create(url).getQuery();
			return query != null && query.contains("ex=") && query.contains("is=")
					&& query.contains("hm=");
		} catch (IllegalArgumentException e) {
			return false;
		}
	}
}
