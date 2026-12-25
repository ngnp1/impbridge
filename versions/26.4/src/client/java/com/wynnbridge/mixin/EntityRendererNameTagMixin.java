package com.wynnbridge.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.wynnbridge.PlayerTitles;
import com.wynnbridge.WynnBridgeClient;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Submits stored player titles above their vanilla name tag. */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererNameTagMixin {
	private static final float LABEL_LINE = 9.0f * 1.15f * 0.025f;
	private static final float TITLE_GAP = 3.0f * 0.025f;
	private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();
	private static final int REPORT_LIMIT = 25;

	@Inject(method = "submitNameDisplay(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V", at = @At("TAIL"))
	private void wynnbridge$submitTitle(EntityRenderState state, PoseStack poseStack,
			SubmitNodeCollector collector, CameraRenderState cameraState, CallbackInfo ci) {
		Component nameTag = state.nameTag;
		if (nameTag == null || state.nameTagAttachment == null) {
			return;
		}

		String title = titleFor(nameTag);
		report(nameTag, title);
		if (title == null) {
			return;
		}

		poseStack.pushPose();
		try {
			float aboveName = LABEL_LINE + TITLE_GAP;
			if (state.scoreText != null) {
				aboveName += LABEL_LINE;
			}
			poseStack.translate(0.0f, aboveName, 0.0f);
			collector.submitNameTag(poseStack, state.nameTagAttachment, 0,
					PlayerTitles.toText(title), !state.isDiscrete, state.lightCoords, cameraState);
		} catch (Throwable throwable) {
			WynnBridgeClient.LOGGER.error("Could not draw a player title", throwable);
		} finally {
			poseStack.popPose();
		}
	}

	private static String titleFor(Component nameTag) {
		String label = nameTag.getString();
		if (label.isEmpty()) {
			return null;
		}
		String title = PlayerTitles.get(label);
		return title != null ? title : PlayerTitles.find(label);
	}

	private static void report(Component nameTag, String title) {
		if (REPORTED.size() >= REPORT_LIMIT) {
			return;
		}
		String label = nameTag.getString();
		if (!label.isEmpty() && REPORTED.add(label.toLowerCase(Locale.ROOT))) {
			WynnBridgeClient.LOGGER.info("label '{}' -> title '{}'", label, title);
		}
	}
}
