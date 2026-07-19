package ing.meowdd.ahsniper;

import ing.meowdd.ahsniper.config.AhSniperConfig;
import ing.meowdd.ahsniper.scanner.AhSniperScannerService;
import java.util.List;
import java.util.Locale;
//? if <26.1
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
//? if >=26.1
/*import net.minecraft.client.gui.GuiGraphicsExtractor;*/
//? if <26.1
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;

public final class AhSniperHudOverlay {
	private static final Identifier HUD_LAYER_ID = Identifier.fromNamespaceAndPath(AhSniperMod.MOD_ID, "live_panel");
	private static boolean firstRenderLogged;

	private AhSniperHudOverlay() {
	}

	public static void register() {
		//? if >=26.1 {
		/*HudElementRegistry.addLast(HUD_LAYER_ID, AhSniperHudOverlay::renderHud);
		AhSniperMod.LOGGER.info("[AH-Sniper] HUD registered with HudElementRegistry.");
		*///?} else {
		boolean registeredWithLayerApi = false;
		try {
			HudElementRegistry.addLast(HUD_LAYER_ID, AhSniperHudOverlay::renderHud);
			registeredWithLayerApi = true;
			AhSniperMod.LOGGER.info("[AH-Sniper] HUD registered with HudElementRegistry.");
		} catch (Throwable error) {
			AhSniperMod.LOGGER.warn("[AH-Sniper] HudElementRegistry unavailable, using HudRenderCallback fallback: {}", error.getMessage());
		}

		if (!registeredWithLayerApi) {
			HudRenderCallback.EVENT.register(AhSniperHudOverlay::renderHud);
		}
		//?}
	}

	//? if >=26.1
	/*private static void renderHud(GuiGraphicsExtractor drawContext, DeltaTracker tickCounter) {*/
	//? if <26.1
	private static void renderHud(GuiGraphics drawContext, DeltaTracker tickCounter) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null) {
			return;
		}
		if (!firstRenderLogged) {
			firstRenderLogged = true;
			AhSniperMod.LOGGER.info("[AH-Sniper] HUD first render pass executed.");
		}

		AhSniperConfig config = AhSniperMod.CONFIG_MANAGER.getConfig();
		if (!config.hudEnabled) {
			return;
		}

		List<AhSniperScannerService.Opportunity> opportunities = AhSniperMod.SCANNER_SERVICE.getLatestOpportunities();
		int shown = Math.min(3, opportunities.size());

		int x = 8;
		int y = 8;
		int width = 308;
		int height = shown == 0 ? 92 : 88 + (shown * 20);

		String scannerStatus = trim(AhSniperMod.SCANNER_SERVICE.getLastScannerStatus(), 40);
		String pollInfo = "waiting";
		long lastPoll = AhSniperMod.SCANNER_SERVICE.getLastPollEpochMs();
		if (lastPoll > 0) {
			long deltaMs = Math.max(0, System.currentTimeMillis() - lastPoll);
			pollInfo = String.format(Locale.US, "%.1fs ago", deltaMs / 1000.0d);
		}
		long polls = AhSniperMod.SCANNER_SERVICE.getTotalPolls();

		int scannerColor = config.scannerEnabled ? 0xFF7EFFAF : 0xFFFF9A88;
		int apiColor = statusColor(scannerStatus);

		// High-contrast marker to confirm HUD visibility instantly.
		text(drawContext, client.font, "AH HUD", x, y - 8, 0xFFFFFFFF, true);

		drawContext.fill(x - 4, y - 4, x + width, y + height, 0xD0101320);
		drawContext.fill(x - 4, y - 4, x + width, y - 3, 0xFF6CA6E8);
		drawContext.fill(x - 4, y + height - 1, x + width, y + height, 0xFF6CA6E8);
		drawContext.fill(x - 4, y - 4, x - 3, y + height, 0xFF6CA6E8);
		drawContext.fill(x + width - 1, y - 4, x + width, y + height, 0xFF6CA6E8);

		text(drawContext, client.font, "AH-Sniper Live Panel", x, y, 0xFFFFE5B8, true);
		text(
			drawContext,
			client.font,
			"SCANNER: " + (config.scannerEnabled ? "ON" : "OFF"),
			x,
			y + 12,
			scannerColor,
			false
		);
		text(drawContext, client.font, "API: " + scannerStatus, x + 114, y + 12, apiColor, false);
		text(drawContext, client.font, "POLL: " + pollInfo + "  |  TOTAL: " + polls, x, y + 24, 0xFFC7D3E8, false);
		text(
			drawContext,
			client.font,
			"FILTERS: +" + config.minProfitMillions + "M profit  |  -" + config.minGapToNextBinMillions + "M vs prev cheapest  |  <= " + config.maxBuyPriceMillions + "M",
			x,
			y + 36,
			0xFFF3D39B,
			false
		);
		drawContext.fill(x, y + 45, x + width - 8, y + 46, 0xFF3E5F88);

		int lineY = y + 52;
		if (shown == 0) {
			text(drawContext, client.font, "No opportunities yet.", x, lineY, 0xFFB8BEC8, false);
			text(drawContext, client.font, "Learning global market medians per variant...", x, lineY + 12, 0xFF9CA8BC, false);
			return;
		}

		for (int i = 0; i < shown; i++) {
			AhSniperScannerService.Opportunity opportunity = opportunities.get(i);
			String lineA = String.format(Locale.US, "%d) %s", i + 1, trim(opportunity.itemName, 34));
			String lineB = String.format(
				Locale.US,
				"   Profit +%s  |  Buy %s  |  Prev %s",
				formatMillions(opportunity.estimatedProfitCoins),
				formatMillions(opportunity.buyPriceCoins),
				formatMillions(opportunity.referencePriceCoins)
			);

			int rowY = lineY + (i * 20);
			text(drawContext, client.font, lineA, x, rowY, 0xFFDCE8F8, false);
			text(drawContext, client.font, lineB, x, rowY + 10, 0xFF7EFFAF, false);
		}
	}

	//? if >=26.1 {
	/*private static void text(GuiGraphicsExtractor ctx, Font font, String value, int x, int y, int color, boolean shadow) {
		ctx.text(font, value, x, y, color, shadow);
	}
	*///?} else {
	private static void text(GuiGraphics ctx, Font font, String value, int x, int y, int color, boolean shadow) {
		ctx.drawString(font, value, x, y, color, shadow);
	}
	//?}

	private static String formatMillions(long coins) {
		return String.format(Locale.US, "%.1fM", coins / 1_000_000.0d);
	}

	private static String trim(String value, int maxLen) {
		if (value == null || value.isBlank()) {
			return "-";
		}
		if (value.length() <= maxLen) {
			return value;
		}
		return value.substring(0, maxLen - 3) + "...";
	}

	private static int statusColor(String status) {
		if (status == null || status.isBlank()) {
			return 0xFFD0D7E3;
		}
		String normalized = status.toLowerCase(Locale.ROOT);
		if (normalized.startsWith("ok")) {
			return 0xFF7EFFAF;
		}
		if (normalized.startsWith("error")) {
			return 0xFFFF9A88;
		}
		return 0xFFE8D596;
	}
}
