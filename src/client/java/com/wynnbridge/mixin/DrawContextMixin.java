package com.wynnbridge.mixin;

import com.wynnbridge.chat.ImagePreviewManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.net.URI;

/**
 * Replaces the tooltip of a previewable image link with a centered image/GIF
 * preview. The link's hover text carries {@link ImagePreviewManager#HOVER_MARKER};
 * the click event carries the canonical URL, so other mods appending to the
 * tooltip cannot change what is fetched.
 */
@Mixin(DrawContext.class)
public class DrawContextMixin {
	@Inject(method = "drawHoverEvent", at = @At("HEAD"), cancellable = true)
	private void wynnbridge$previewImage(TextRenderer textRenderer, Style style,
			int mouseX, int mouseY, CallbackInfo ci) {
		if (style == null
				|| !(style.getHoverEvent() instanceof HoverEvent.ShowText showText)
				|| !(style.getClickEvent() instanceof ClickEvent.OpenUrl openUrl)) {
			return;
		}
		if (!showText.value().getString().contains(ImagePreviewManager.HOVER_MARKER)) {
			return;
		}
		URI uri = openUrl.uri();
		String url = uri.toString();
		if (!ImagePreviewManager.isPreviewable(url)) {
			return;
		}

		DrawContext context = (DrawContext) (Object) this;
		MinecraftClient client = MinecraftClient.getInstance();
		int screenWidth = client.getWindow().getScaledWidth();
		int screenHeight = client.getWindow().getScaledHeight();
		int width = ImagePreviewManager.getWidth(url);
		int height = ImagePreviewManager.getHeight(url);
		int boxWidth = width > 0 ? width : 100;
		int boxHeight = height > 0 ? height : 16;
		int x = (screenWidth - boxWidth) / 2;
		int y = (screenHeight - boxHeight) / 2;

		context.fill(x - 2, y - 2, x + boxWidth + 2, y + boxHeight + 2, 0xCC000000);
		ImagePreviewManager.renderPreview(context, url, x, y);
		ci.cancel();
	}
}
