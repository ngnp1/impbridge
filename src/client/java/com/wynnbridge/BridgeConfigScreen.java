package com.wynnbridge;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.text.TextColor;

import java.util.function.Consumer;

/** Small settings screen for the bridge chat directions and colours. */
public final class BridgeConfigScreen extends Screen {
	private static final int PANEL_WIDTH = 260;
	private static final int PANEL_HEIGHT = 210;
	private static final int BUTTON_WIDTH = PANEL_WIDTH - 40;
	private static final int BUTTON_HEIGHT = 20;

	private static final int SWATCH_LEFT = 92;
	private static final int SWATCH_SIZE = 11;
	private static final int FIELD_LEFT = 110;
	private static final int FIELD_WIDTH = 110;
	private static final int NAME_ROW = 56;
	private static final int MESSAGE_ROW = 82;
	private static final int PREVIEW_ROW = 112;
	private static final int DONE_ROW = 130;
	private static final String PREVIEW_AUTHOR = "Alice";
	private static final String PREVIEW_MESSAGE = "hello from Discord";

	private final BridgeConfig config;
	private ButtonWidget forwardButton;
	private ButtonWidget receiveButton;
	private ButtonWidget previewsButton;
	private ButtonWidget sizeButton;
	private TextFieldWidget nameField;
	private TextFieldWidget messageField;

	public BridgeConfigScreen(BridgeConfig config) {
		super(Text.literal("Imperial Client Chat"));
		this.config = config;
	}

	@Override
	protected void init() {
		super.init();

		int x = panelLeft() + 20;
		int y = panelTop() + 44;

		forwardButton = addDrawableChild(ButtonWidget.builder(Text.empty(), button -> {
			config.forwardGuildChat = !config.forwardGuildChat;
			config.save();
			refreshLabels();
		}).dimensions(x, y, BUTTON_WIDTH, BUTTON_HEIGHT).build());

		receiveButton = addDrawableChild(ButtonWidget.builder(Text.empty(), button -> {
			config.showDiscordChat = !config.showDiscordChat;
			config.save();
			refreshLabels();
		}).dimensions(x, y + 28, BUTTON_WIDTH, BUTTON_HEIGHT).build());

		nameField = addColorField(x + FIELD_LEFT, y + NAME_ROW, "Bridge name",
				config.chatNameColor, config::setChatNameColor);
		messageField = addColorField(x + FIELD_LEFT, y + MESSAGE_ROW, "Bridge message",
				config.chatColor, config::setChatColor);

		addDrawableChild(ButtonWidget.builder(Text.literal("Done"), button -> close())
				.dimensions(x + 160, y + DONE_ROW, 60, BUTTON_HEIGHT).build());

		previewsButton = addDrawableChild(ButtonWidget.builder(Text.empty(), button -> {
			config.showImagePreviews = !config.showImagePreviews;
			config.save();
			refreshLabels();
		}).dimensions(x, y + DONE_ROW, 95, BUTTON_HEIGHT).build());

		sizeButton = addDrawableChild(ButtonWidget.builder(Text.empty(), button -> {
			config.imagePreviewSize = nextPreviewSize(config.imagePreviewSizePercent());
			config.save();
			refreshLabels();
		}).dimensions(x + 100, y + DONE_ROW, 55, BUTTON_HEIGHT).build());

		refreshLabels();
	}

	private static final int[] PREVIEW_SIZES = {25, 40, 50, 60, 75};

	private static int nextPreviewSize(int current) {
		for (int size : PREVIEW_SIZES) {
			if (size > current) {
				return size;
			}
		}
		return PREVIEW_SIZES[0];
	}

	/** A hex field that applies its value as soon as a complete colour is typed. */
	private TextFieldWidget addColorField(int x, int y, String label, String value,
			Consumer<String> listener) {
		TextFieldWidget field = addDrawableChild(new TextFieldWidget(this.textRenderer,
				x, y, FIELD_WIDTH, BUTTON_HEIGHT, Text.literal(label)));
		field.setMaxLength(7);
		field.setPlaceholder(Text.literal("#RRGGBB"));
		field.setTextPredicate(BridgeConfigScreen::isHexInput);
		field.setText(value == null ? "" : value);
		field.setChangedListener(listener);
		return field;
	}

	private static boolean isHexInput(String value) {
		String hex = value.startsWith("#") ? value.substring(1) : value;
		return hex.length() <= 6 && hex.chars().allMatch(c -> Character.digit(c, 16) >= 0);
	}

	private void refreshLabels() {
		forwardButton.setMessage(Text.literal("Guild chat to Discord: " + onOff(config.forwardGuildChat)));
		receiveButton.setMessage(Text.literal("Discord chat in game: " + onOff(config.showDiscordChat)));
		previewsButton.setMessage(Text.literal("Previews: " + onOff(config.showImagePreviews)));
		sizeButton.setMessage(Text.literal("Size " + config.imagePreviewSizePercent() + "%"));
	}

	private static String onOff(boolean enabled) {
		return enabled ? "On" : "Off";
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		super.render(context, mouseX, mouseY, delta);

		int center = this.width / 2;
		context.drawCenteredTextWithShadow(this.textRenderer, this.title, center, panelTop() + 16, 0xFFFFFFFF);
		context.drawCenteredTextWithShadow(this.textRenderer,
				Text.literal("Changes apply immediately"), center, panelTop() + 30, 0xFFA0A0A0);

		int x = panelLeft() + 20;
		int y = panelTop() + 44;
		drawColorRow(context, x, y + NAME_ROW, "Bridge name", config.chatNameColorRgb());
		drawColorRow(context, x, y + MESSAGE_ROW, "Bridge message", config.chatColorRgb());

		int previewY = y + PREVIEW_ROW;
		if (BridgeConfig.parseHexColor(nameField.getText()) != null
				&& BridgeConfig.parseHexColor(messageField.getText()) != null) {
			Text preview = Text.empty()
					.append(Text.literal(PREVIEW_AUTHOR + ":")
							.styled(style -> style.withColor(TextColor.fromRgb(config.chatNameColorRgb()))))
					.append(Text.literal(" " + PREVIEW_MESSAGE)
							.styled(style -> style.withColor(TextColor.fromRgb(config.chatColorRgb()))));
			context.drawCenteredTextWithShadow(this.textRenderer, preview, center, previewY, 0xFFFFFFFF);
		} else {
			context.drawCenteredTextWithShadow(this.textRenderer,
					Text.literal("Use six hex digits, e.g. #FD4988"), center, previewY, 0xFFA0A0A0);
		}
	}

	private void drawColorRow(DrawContext context, int x, int rowY, String label, int color) {
		int labelY = rowY + 6;
		context.drawTextWithShadow(this.textRenderer, Text.literal(label), x, labelY, 0xFFFFFFFF);

		int swatchX = x + SWATCH_LEFT;
		int swatchY = rowY + 5;
		context.fill(swatchX - 1, swatchY - 1, swatchX + SWATCH_SIZE + 1, swatchY + SWATCH_SIZE + 1, 0xFF000000);
		context.fill(swatchX, swatchY, swatchX + SWATCH_SIZE, swatchY + SWATCH_SIZE, 0xFF000000 | color);
	}

	@Override
	public void close() {
		boolean valid = true;
		if (nameField != null && config.setChatNameColor(nameField.getText()) != null) {
			valid = false;
		}
		if (messageField != null && config.setChatColor(messageField.getText()) != null) {
			valid = false;
		}
		if (!valid) {
			// Keep the last valid colours when a field was left incomplete.
			config.save();
		}
		if (this.client != null) {
			this.client.setScreen(null);
		}
	}

	private int panelLeft() {
		return (this.width - PANEL_WIDTH) / 2;
	}

	private int panelTop() {
		return (this.height - PANEL_HEIGHT) / 2;
	}
}
