package com.wynnbridge;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

/** Small settings screen for the bridge chat directions and colour. */
public final class BridgeConfigScreen extends Screen {
	private static final int PANEL_WIDTH = 260;
	private static final int PANEL_HEIGHT = 200;
	private static final int BUTTON_WIDTH = PANEL_WIDTH - 40;
	private static final int BUTTON_HEIGHT = 20;

	private static final int LABEL_OFFSET = 60;
	private static final int FIELD_OFFSET = 72;
	private static final int PREVIEW_OFFSET = 100;
	private static final int DONE_OFFSET = 120;
	private static final String PREVIEW_AUTHOR = "Alice";
	private static final String PREVIEW_MESSAGE = "hello from Discord";

	private final BridgeConfig config;
	private ButtonWidget forwardButton;
	private ButtonWidget receiveButton;
	private TextFieldWidget colorField;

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

		colorField = addDrawableChild(new TextFieldWidget(this.textRenderer,
				x, y + FIELD_OFFSET, BUTTON_WIDTH, BUTTON_HEIGHT,
				Text.literal("Bridge chat colour")));
		colorField.setMaxLength(7);
		colorField.setPlaceholder(Text.literal(BridgeConfig.DEFAULT_CHAT_COLOR));
		colorField.setTextPredicate(BridgeConfigScreen::isHexInput);
		colorField.setText(config.chatColor);
		colorField.setChangedListener(this::applyColor);

		addDrawableChild(ButtonWidget.builder(Text.literal("Done"), button -> close())
				.dimensions(x, y + DONE_OFFSET, BUTTON_WIDTH, BUTTON_HEIGHT).build());

		refreshLabels();
	}

	/** Applies a complete colour as soon as it is typed, keeping the last valid one otherwise. */
	private void applyColor(String value) {
		config.setChatColor(value);
	}

	private static boolean isHexInput(String value) {
		String hex = value.startsWith("#") ? value.substring(1) : value;
		return hex.length() <= 6 && hex.chars().allMatch(c -> Character.digit(c, 16) >= 0);
	}

	private void refreshLabels() {
		forwardButton.setMessage(Text.literal("Guild chat to Discord: " + onOff(config.forwardGuildChat)));
		receiveButton.setMessage(Text.literal("Discord chat in game: " + onOff(config.showDiscordChat)));
	}

	private static String onOff(boolean enabled) {
		return enabled ? "On" : "Off";
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		super.render(context, mouseX, mouseY, delta);

		int center = this.width / 2;
		context.drawCenteredTextWithShadow(this.textRenderer, this.title, center, panelTop() + 16, 0xFFFFFF);
		context.drawCenteredTextWithShadow(this.textRenderer,
				Text.literal("Changes apply immediately"), center, panelTop() + 30, 0xFFA0A0A0);

		int x = panelLeft() + 20;
		int labelY = panelTop() + 44 + LABEL_OFFSET;
		String label = "Bridge chat colour";
		context.drawTextWithShadow(this.textRenderer, Text.literal(label), x, labelY, 0xFFFFFF);

		int color = config.chatColorRgb();
		int swatchX = x + this.textRenderer.getWidth(label) + 6;
		context.fill(swatchX, labelY - 1, swatchX + 11, labelY + 10, 0xFF000000 | color);

		int previewY = panelTop() + 44 + PREVIEW_OFFSET;
		if (BridgeConfig.parseHexColor(colorField.getText()) != null) {
			context.drawCenteredTextWithShadow(this.textRenderer,
					Text.literal(PREVIEW_AUTHOR + ": " + PREVIEW_MESSAGE), center, previewY, 0xFF000000 | color);
		} else {
			context.drawCenteredTextWithShadow(this.textRenderer,
					Text.literal("Use six hex digits, e.g. #FD4988"), center, previewY, 0xFFA0A0A0);
		}
	}

	@Override
	public void close() {
		if (colorField != null && config.setChatColor(colorField.getText()) != null) {
			// Keep the last valid colour when the field was left incomplete.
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
