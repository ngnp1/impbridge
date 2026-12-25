package com.wynnbridge;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;

import java.util.function.Consumer;

/** Small settings screen for the bridge chat directions and colours. */
public final class BridgeConfigScreen extends Screen {
	private static final int PANEL_WIDTH = 260;
	private static final int PANEL_HEIGHT = 184;
	private static final int BUTTON_WIDTH = PANEL_WIDTH - 40;
	private static final int BUTTON_HEIGHT = 20;

	private static final int SWATCH_LEFT = 92;
	private static final int SWATCH_SIZE = 11;
	private static final int FIELD_LEFT = 110;
	private static final int FIELD_WIDTH = 110;
	private static final int NAME_ROW = 28;
	private static final int MESSAGE_ROW = 54;
	private static final int PREVIEW_ROW = 84;
	private static final int DONE_ROW = 102;
	private static final String PREVIEW_AUTHOR = "Bob";
	private static final String PREVIEW_MESSAGE = "hello from the other side";

	private final BridgeConfig config;
	private Button receiveButton;
	private EditBox nameField;
	private EditBox messageField;

	public BridgeConfigScreen(BridgeConfig config) {
		super(Component.literal("Imperial Client"));
		this.config = config;
	}

	@Override
	protected void init() {
		super.init();

		int x = panelLeft() + 20;
		int y = panelTop() + 44;

		receiveButton = addRenderableWidget(Button.builder(Component.empty(), button -> {
			config.showDiscordChat = !config.showDiscordChat;
			config.save();
			refreshLabels();
		}).bounds(x, y, BUTTON_WIDTH, BUTTON_HEIGHT).build());

		nameField = addColorField(x + FIELD_LEFT, y + NAME_ROW, "Bridge name",
				config.chatNameColor, config::setChatNameColor);
		messageField = addColorField(x + FIELD_LEFT, y + MESSAGE_ROW, "Bridge message",
				config.chatColor, config::setChatColor);

		addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
				.bounds(x + (BUTTON_WIDTH - 60) / 2, y + DONE_ROW, 60, BUTTON_HEIGHT).build());

		refreshLabels();
	}

	/** A hex field that applies its value as soon as a complete colour is typed. */
	private EditBox addColorField(int x, int y, String label, String value,
			Consumer<String> listener) {
		EditBox field = addRenderableWidget(new EditBox(this.font,
				x, y, FIELD_WIDTH, BUTTON_HEIGHT, Component.literal(label)));
		field.setMaxLength(7);
		field.setHint(Component.literal("#RRGGBB"));

		field.setValue(value == null ? "" : value);
		field.setResponder(listener);
		return field;
	}


	private void refreshLabels() {
		receiveButton.setMessage(Component.literal("Discord chat in game: " + onOff(config.showDiscordChat)));
	}

	private static String onOff(boolean enabled) {
		return enabled ? "On" : "Off";
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor context) {
		super.extractRenderState(context);

		int center = this.width / 2;
		context.centeredText(this.font, this.title, center, panelTop() + 16, 0xFFFFFFFF);

		int x = panelLeft() + 20;
		int y = panelTop() + 44;
		drawColorRow(context, x, y + NAME_ROW, "Bridge name", config.chatNameColorRgb());
		drawColorRow(context, x, y + MESSAGE_ROW, "Bridge message", config.chatColorRgb());

		int previewY = y + PREVIEW_ROW;
		if (BridgeConfig.parseHexColor(nameField.getValue()) != null
				&& BridgeConfig.parseHexColor(messageField.getValue()) != null) {
			Component preview = Component.empty()
					.append(Component.literal(PREVIEW_AUTHOR + ":")
							.withStyle(style -> style.withColor(TextColor.fromRgb(config.chatNameColorRgb()))))
					.append(Component.literal(" " + PREVIEW_MESSAGE)
							.withStyle(style -> style.withColor(TextColor.fromRgb(config.chatColorRgb()))));
			context.centeredText(this.font, preview, center, previewY, 0xFFFFFFFF);
		} else {
			context.centeredText(this.font,
					Component.literal("Use six hex digits, e.g. #FD4988"), center, previewY, 0xFFA0A0A0);
		}
	}

	private void drawColorRow(GuiGraphicsExtractor context, int x, int rowY, String label, int color) {
		int labelY = rowY + 6;
		context.text(this.font, Component.literal(label), x, labelY, 0xFFFFFFFF);

		int swatchX = x + SWATCH_LEFT;
		int swatchY = rowY + 5;
		context.fill(swatchX - 1, swatchY - 1, swatchX + SWATCH_SIZE + 1, swatchY + SWATCH_SIZE + 1, 0xFF000000);
		context.fill(swatchX, swatchY, swatchX + SWATCH_SIZE, swatchY + SWATCH_SIZE, 0xFF000000 | color);
	}

	@Override
	public void onClose() {
		boolean valid = true;
		if (nameField != null && config.setChatNameColor(nameField.getValue()) != null) {
			valid = false;
		}
		if (messageField != null && config.setChatColor(messageField.getValue()) != null) {
			valid = false;
		}
		if (!valid) {
			// Keep the last valid colours when a field was left incomplete.
			config.save();
		}
		this.minecraft.setScreenAndShow(null);
	}

	private int panelLeft() {
		return (this.width - PANEL_WIDTH) / 2;
	}

	private int panelTop() {
		return (this.height - PANEL_HEIGHT) / 2;
	}
}
