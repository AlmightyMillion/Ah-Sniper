package ing.meowdd.ahsniper.ui;

import ing.meowdd.ahsniper.AhSniperMod;
import ing.meowdd.ahsniper.config.AhSniperConfig;
import net.minecraft.client.Minecraft;
//? if >=26.1
/*import net.minecraft.client.gui.GuiGraphicsExtractor;*/
//? if <26.1
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

public class AhSniperConfigScreen extends Screen {
	private static final int PANEL_WIDTH = 430;
	// Was 296: too short, the "Stored: ..." hint line under the webhook field
	// landed almost exactly on top of the action button row (both around
	// panelTop+252-254), so the buttons painted over the text every frame.
	private static final int PANEL_HEIGHT = 322;
	private static final int CONTENT_PADDING = 20;
	private static final int FIELD_HEIGHT = 18;
	private static final int ROW_HEIGHT = 24;

	private final Screen parent;

	private boolean scannerEnabled;
	private boolean hudEnabled;
	private boolean chatAlertsEnabled;
	private boolean soundAlertsEnabled;

	private EditBox minProfitField;
	private EditBox minGapField;
	private EditBox maxBuyField;
	private EditBox intervalField;
	private EditBox cooldownField;
	private EditBox webhookField;
	private String existingWebhook = "";

	private String statusMessage = "";
	private int statusColor = 0xFFBFD0FF;
	private int panelLeft;
	private int panelTop;
	private int labelX;
	private int fieldX;
	private int firstRowY;

	public AhSniperConfigScreen(Screen parent) {
		super(Component.literal("AH-Sniper Control Panel"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		AhSniperConfig cfg = AhSniperMod.CONFIG_MANAGER.getConfig();
		AhSniperMod.LOGGER.info(
			"[AH-Sniper] Panel opened, read scanner={}, hud={}, minProfit={}M from {}.",
			cfg.scannerEnabled,
			cfg.hudEnabled,
			cfg.minProfitMillions,
			AhSniperMod.CONFIG_MANAGER.getConfigPath()
		);
		scannerEnabled = cfg.scannerEnabled;
		hudEnabled = cfg.hudEnabled;
		chatAlertsEnabled = cfg.chatAlertsEnabled;
		soundAlertsEnabled = cfg.soundAlertsEnabled;
		existingWebhook = cfg.discordWebhook == null ? "" : cfg.discordWebhook.trim();

		panelLeft = (width - PANEL_WIDTH) / 2;
		panelTop = (height - PANEL_HEIGHT) / 2;
		int contentLeft = panelLeft + CONTENT_PADDING;
		int contentRight = panelLeft + PANEL_WIDTH - CONTENT_PADDING;
		int contentWidth = contentRight - contentLeft;
		int toggleGap = 10;
		int toggleWidth = (contentWidth - toggleGap) / 2;
		int togglesY = panelTop + 40;
		firstRowY = panelTop + 108;
		labelX = contentLeft + 6;
		fieldX = contentLeft + 170;
		int numberFieldWidth = 100;
		int webhookFieldWidth = contentRight - fieldX;

		addRenderableWidget(Button.builder(toggleLabel("Scanner", scannerEnabled), button -> {
			scannerEnabled = !scannerEnabled;
			button.setMessage(toggleLabel("Scanner", scannerEnabled));
		}).bounds(contentLeft, togglesY, toggleWidth, 20).build());

		addRenderableWidget(Button.builder(toggleLabel("HUD", hudEnabled), button -> {
			hudEnabled = !hudEnabled;
			button.setMessage(toggleLabel("HUD", hudEnabled));
		}).bounds(contentLeft + toggleWidth + toggleGap, togglesY, toggleWidth, 20).build());

		addRenderableWidget(Button.builder(toggleLabel("Chat Alerts", chatAlertsEnabled), button -> {
			chatAlertsEnabled = !chatAlertsEnabled;
			button.setMessage(toggleLabel("Chat Alerts", chatAlertsEnabled));
		}).bounds(contentLeft, togglesY + 26, toggleWidth, 20).build());

		addRenderableWidget(Button.builder(toggleLabel("Sound Alerts", soundAlertsEnabled), button -> {
			soundAlertsEnabled = !soundAlertsEnabled;
			button.setMessage(toggleLabel("Sound Alerts", soundAlertsEnabled));
		}).bounds(contentLeft + toggleWidth + toggleGap, togglesY + 26, toggleWidth, 20).build());

		minProfitField = createNumberField(fieldX, firstRowY, numberFieldWidth, cfg.minProfitMillions);
		minGapField = createNumberField(fieldX, firstRowY + ROW_HEIGHT, numberFieldWidth, cfg.minGapToNextBinMillions);
		maxBuyField = createNumberField(fieldX, firstRowY + (ROW_HEIGHT * 2), numberFieldWidth, cfg.maxBuyPriceMillions);
		intervalField = createNumberField(fieldX, firstRowY + (ROW_HEIGHT * 3), numberFieldWidth, cfg.pollIntervalMs);
		cooldownField = createNumberField(fieldX, firstRowY + (ROW_HEIGHT * 4), numberFieldWidth, cfg.alertCooldownSeconds);

		webhookField = new EditBox(
			font,
			fieldX,
			firstRowY + (ROW_HEIGHT * 5),
			webhookFieldWidth,
			FIELD_HEIGHT,
			Component.literal("Discord webhook")
		);
		webhookField.setValue("");
		webhookField.setHint(Component.literal("Insert hook link here to receive notifications"));
		webhookField.setMaxLength(240);
		// Vanilla's bordered EditBox texture is a light stone panel; against
		// our dark theme that leaves white text barely visible, so we draw
		// our own dark background (see render()) and disable the vanilla one.
		webhookField.setBordered(false);
		webhookField.setTextColor(0xFFFFFFFF);
		webhookField.setTextColorUneditable(0xFFFFFFFF);
		addRenderableWidget(webhookField);

		int actionY = panelTop + PANEL_HEIGHT - 24 - CONTENT_PADDING;
		int actionGap = 8;
		int actionWidth = (contentWidth - (actionGap * 2)) / 3;
		addRenderableWidget(Button.builder(Component.literal("Apply"), button -> applyAndClose())
			.bounds(contentLeft, actionY, actionWidth, 20)
			.build());
		addRenderableWidget(Button.builder(Component.literal("Cancel"), button -> onClose())
			.bounds(contentLeft + actionWidth + actionGap, actionY, actionWidth, 20)
			.build());
		addRenderableWidget(Button.builder(Component.literal("Reset Defaults"), button -> resetFieldsToDefaults())
			.bounds(contentLeft + (actionWidth * 2) + (actionGap * 2), actionY, actionWidth, 20)
			.build());
	}

	private EditBox createNumberField(int x, int y, int w, int value) {
		EditBox field = new EditBox(font, x, y, w, FIELD_HEIGHT, Component.empty());
		field.setValue(Integer.toString(value));
		field.setMaxLength(8);
		// See webhookField above: vanilla's light bordered texture is
		// illegible against our dark theme.
		field.setBordered(false);
		field.setTextColor(0xFFFFFFFF);
		field.setTextColorUneditable(0xFFFFFFFF);
		addRenderableWidget(field);
		return field;
	}

	private Component toggleLabel(String name, boolean enabled) {
		return Component.literal(name + ": " + (enabled ? "ON" : "OFF"));
	}

	private void resetFieldsToDefaults() {
		minProfitField.setValue("25");
		minGapField.setValue("30");
		maxBuyField.setValue("2500");
		intervalField.setValue("1800");
		cooldownField.setValue("20");
		webhookField.setValue("");
		statusMessage = "Defaults loaded. Press Apply to save.";
		statusColor = 0xFF9FE39F;
	}

	private void applyAndClose() {
		AhSniperConfig cfg = AhSniperMod.CONFIG_MANAGER.getConfig();

		AhSniperMod.LOGGER.info(
			"[AH-Sniper] Apply clicked, raw field values: minProfit='{}' minGap='{}' maxBuy='{}' interval='{}' cooldown='{}' webhookLen={}",
			minProfitField.getValue(),
			minGapField.getValue(),
			maxBuyField.getValue(),
			intervalField.getValue(),
			cooldownField.getValue(),
			webhookField.getValue().length()
		);

		String webhookInput = webhookField.getValue().trim();
		String webhook;
		if (webhookInput.isEmpty()) {
			webhook = existingWebhook;
		} else if ("CLEAR".equalsIgnoreCase(webhookInput)) {
			webhook = "";
		} else {
			webhook = webhookInput;
		}

		if (!webhook.isEmpty() && !webhook.startsWith("https://")) {
			statusMessage = "Webhook must start with https://";
			statusColor = 0xFFFF8A8A;
			return;
		}

		cfg.scannerEnabled = scannerEnabled;
		cfg.hudEnabled = hudEnabled;
		cfg.chatAlertsEnabled = chatAlertsEnabled;
		cfg.soundAlertsEnabled = soundAlertsEnabled;
		cfg.minProfitMillions = parseInt(minProfitField, 1, 2000, cfg.minProfitMillions);
		cfg.minGapToNextBinMillions = parseInt(minGapField, 1, 5000, cfg.minGapToNextBinMillions);
		cfg.maxBuyPriceMillions = parseInt(maxBuyField, 1, 10000, cfg.maxBuyPriceMillions);
		cfg.pollIntervalMs = parseInt(intervalField, 500, 15000, cfg.pollIntervalMs);
		cfg.alertCooldownSeconds = parseInt(cooldownField, 5, 300, cfg.alertCooldownSeconds);
		cfg.discordWebhook = webhook;
		existingWebhook = webhook;
		AhSniperMod.CONFIG_MANAGER.save();

		Minecraft client = Minecraft.getInstance();
		if (client.level != null) {
			if (cfg.scannerEnabled) {
				AhSniperMod.SCANNER_SERVICE.restart(cfg);
			} else {
				AhSniperMod.SCANNER_SERVICE.stop();
			}
		}

		if (client.player != null) {
			sendMessage(client.player, Component.literal("[AH-Sniper] Config applied.").withColor(0x7EFFAF), false);
		}
		onClose();
	}

	// 26.1+ split Player#displayClientMessage(Component, boolean) into two
	// separate methods; this shim keeps the call site above unchanged.
	//? if >=26.1 {
	/*private static void sendMessage(Player player, Component message, boolean actionBar) {
		if (actionBar) {
			player.sendOverlayMessage(message);
		} else {
			player.sendSystemMessage(message);
		}
	}
	*///?} else {
	private static void sendMessage(Player player, Component message, boolean actionBar) {
		player.displayClientMessage(message, actionBar);
	}
	//?}

	private static int parseInt(EditBox field, int min, int max, int fallback) {
		try {
			return Mth.clamp(Integer.parseInt(field.getValue().trim()), min, max);
		} catch (Exception ignored) {
			return fallback;
		}
	}

	@Override
	public void onClose() {
		// 26.2 moved the current-screen accessors from Minecraft onto Minecraft.gui.
		//? if >=26.2
		/*Minecraft.getInstance().gui.setScreen(parent);*/
		//? if <26.2
		Minecraft.getInstance().setScreen(parent);
	}

	@Override
	//? if >=26.1
	/*public void extractRenderState(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, float partialTick) {*/
	//? if <26.1
	public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
		guiGraphics.fill(0, 0, width, height, 0xB0080C1A);
		guiGraphics.fill(panelLeft, panelTop, panelLeft + PANEL_WIDTH, panelTop + PANEL_HEIGHT, 0xE0121A30);
		guiGraphics.fill(panelLeft, panelTop, panelLeft + PANEL_WIDTH, panelTop + 1, 0xFF6CA6E8);
		guiGraphics.fill(panelLeft, panelTop + PANEL_HEIGHT - 1, panelLeft + PANEL_WIDTH, panelTop + PANEL_HEIGHT, 0xFF6CA6E8);
		guiGraphics.fill(panelLeft, panelTop, panelLeft + 1, panelTop + PANEL_HEIGHT, 0xFF6CA6E8);
		guiGraphics.fill(panelLeft + PANEL_WIDTH - 1, panelTop, panelLeft + PANEL_WIDTH, panelTop + PANEL_HEIGHT, 0xFF6CA6E8);

		centeredText(guiGraphics, font, title, width / 2, panelTop + 10, 0xFFFFE5B8);
		centeredText(guiGraphics, font, "Set ranges, toggles, and webhook without commands", width / 2, panelTop + 22, 0xFF98A9CB);

		int contentLeft = panelLeft + CONTENT_PADDING;
		int contentRight = panelLeft + PANEL_WIDTH - CONTENT_PADDING;
		int formTop = firstRowY - 6;
		int formBottom = firstRowY + (ROW_HEIGHT * 6) + 18;

		guiGraphics.fill(contentLeft, formTop, contentRight, formBottom, 0x301D2A47);
		guiGraphics.fill(contentLeft, formTop, contentRight, formTop + 1, 0x50597FB8);
		guiGraphics.fill(contentLeft, formBottom - 1, contentRight, formBottom, 0x50597FB8);

		// Dark backgrounds for the borderless EditBox fields (see setBordered(false)
		// above), drawn before every text() call below so labels always end up
		// on top and can never get painted over.
		int numberFieldWidth = 100;
		int webhookFieldWidth = contentRight - fieldX;
		fieldBackground(guiGraphics, fieldX, firstRowY, numberFieldWidth);
		fieldBackground(guiGraphics, fieldX, firstRowY + ROW_HEIGHT, numberFieldWidth);
		fieldBackground(guiGraphics, fieldX, firstRowY + (ROW_HEIGHT * 2), numberFieldWidth);
		fieldBackground(guiGraphics, fieldX, firstRowY + (ROW_HEIGHT * 3), numberFieldWidth);
		fieldBackground(guiGraphics, fieldX, firstRowY + (ROW_HEIGHT * 4), numberFieldWidth);
		fieldBackground(guiGraphics, fieldX, firstRowY + (ROW_HEIGHT * 5), webhookFieldWidth);

		text(guiGraphics, font, "Toggles", contentLeft, panelTop + 31, 0xFFF3D39B, false);
		text(guiGraphics, font, "Filters & Routing", contentLeft, firstRowY - 20, 0xFFF3D39B, false);
		text(guiGraphics, font, "Min Profit (M):", labelX, firstRowY + 5, 0xFFD5DEEF, false);
		text(guiGraphics, font, "Min Gap Prev (M):", labelX, firstRowY + ROW_HEIGHT + 5, 0xFFD5DEEF, false);
		text(guiGraphics, font, "Max Buy (M):", labelX, firstRowY + (ROW_HEIGHT * 2) + 5, 0xFFD5DEEF, false);
		text(guiGraphics, font, "Poll Interval (ms):", labelX, firstRowY + (ROW_HEIGHT * 3) + 5, 0xFFD5DEEF, false);
		text(guiGraphics, font, "Alert Cooldown (s):", labelX, firstRowY + (ROW_HEIGHT * 4) + 5, 0xFFD5DEEF, false);
		text(guiGraphics, font, "Discord Webhook:", labelX, firstRowY + (ROW_HEIGHT * 5) + 5, 0xFFD5DEEF, false);
		text(
			guiGraphics,
			font,
			"Stored: " + (existingWebhook.isBlank() ? "none" : "configured")
				+ "  |  leave empty = keep  |  type CLEAR = remove",
			labelX,
			firstRowY + (ROW_HEIGHT * 6) + 2,
			0xFF98A9CB,
			false
		);

		if (!statusMessage.isBlank()) {
			centeredText(guiGraphics, font, statusMessage, width / 2, panelTop + PANEL_HEIGHT - 42, statusColor);
		}

		//? if >=26.1
		/*super.extractRenderState(guiGraphics, mouseX, mouseY, partialTick);*/
		//? if <26.1
		super.render(guiGraphics, mouseX, mouseY, partialTick);
	}

	//? if >=26.1 {
	/*private static void text(GuiGraphicsExtractor ctx, net.minecraft.client.gui.Font font, String value, int x, int y, int color, boolean shadow) {
		ctx.text(font, value, x, y, color, shadow);
	}

	private static void centeredText(GuiGraphicsExtractor ctx, net.minecraft.client.gui.Font font, String value, int x, int y, int color) {
		ctx.centeredText(font, value, x, y, color);
	}

	private static void centeredText(GuiGraphicsExtractor ctx, net.minecraft.client.gui.Font font, Component value, int x, int y, int color) {
		ctx.centeredText(font, value, x, y, color);
	}

	private static void fieldBackground(GuiGraphicsExtractor ctx, int x, int y, int w) {
		ctx.fill(x - 2, y - 2, x + w + 2, y + FIELD_HEIGHT + 2, 0xFF0B0F1C);
	}
	*///?} else {
	private static void text(GuiGraphics ctx, net.minecraft.client.gui.Font font, String value, int x, int y, int color, boolean shadow) {
		ctx.drawString(font, value, x, y, color, shadow);
	}

	private static void centeredText(GuiGraphics ctx, net.minecraft.client.gui.Font font, String value, int x, int y, int color) {
		ctx.drawCenteredString(font, value, x, y, color);
	}

	private static void centeredText(GuiGraphics ctx, net.minecraft.client.gui.Font font, Component value, int x, int y, int color) {
		ctx.drawCenteredString(font, value, x, y, color);
	}

	private static void fieldBackground(GuiGraphics ctx, int x, int y, int w) {
		ctx.fill(x - 2, y - 2, x + w + 2, y + FIELD_HEIGHT + 2, 0xFF0B0F1C);
	}
	//?}
}
