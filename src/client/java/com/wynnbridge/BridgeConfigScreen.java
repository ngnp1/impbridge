package com.wynnbridge;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** Small settings screen for the two bridge chat directions. */
public final class BridgeConfigScreen extends Screen {
	private static final int PANEL_WIDTH = 260;
	private static final int PANEL_HEIGHT = 146;
	private static final int BUTTON_WIDTH = PANEL_WIDTH - 40;
	private static final int BUTTON_HEIGHT = 20;

	private final BridgeConfig config;
	private ButtonWidget forwardButton;
	private ButtonWidget receiveButton;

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

		addDrawableChild(ButtonWidget.builder(Text.literal("Done"), button -> close())
				.dimensions(x, y + 68, BUTTON_WIDTH, BUTTON_HEIGHT).build());

		refreshLabels();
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
		context.drawCenteredTextWithShadow(this.client.textRenderer, this.title, center, panelTop() + 16, 0xFFFFFF);
		context.drawCenteredTextWithShadow(this.client.textRenderer,
				Text.literal("Changes apply immediately"), center, panelTop() + 30, 0xFFA0A0A0);
	}

	@Override
	public void close() {
		config.save();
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
