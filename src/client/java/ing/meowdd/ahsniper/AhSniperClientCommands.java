package ing.meowdd.ahsniper;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import ing.meowdd.ahsniper.config.AhSniperConfig;
import ing.meowdd.ahsniper.scanner.AhSniperScannerService;
import ing.meowdd.ahsniper.ui.AhSniperConfigScreen;
import java.util.List;
import java.util.Locale;
//? if >=26.1
/*import net.fabricmc.fabric.api.client.command.v2.ClientCommands;*/
//? if <26.1
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

public final class AhSniperClientCommands {
	private AhSniperClientCommands() {
	}

	// 26.1+ renamed the fabric-api class from ClientCommandManager to
	// ClientCommands; this shim keeps every call site below unchanged.
	//? if >=26.1 {
	/*private static final class ClientCommandManager {
		private ClientCommandManager() {
		}

		static com.mojang.brigadier.builder.LiteralArgumentBuilder<FabricClientCommandSource> literal(String name) {
			return ClientCommands.literal(name);
		}

		static <T> com.mojang.brigadier.builder.RequiredArgumentBuilder<FabricClientCommandSource, T> argument(String name, com.mojang.brigadier.arguments.ArgumentType<T> type) {
			return ClientCommands.argument(name, type);
		}
	}
	*///?}

	public static void register() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(
			ClientCommandManager.literal("ahsniper")
				.executes(context -> sendStatus(context.getSource()))
				.then(ClientCommandManager.literal("status")
					.executes(context -> sendStatus(context.getSource())))
				.then(ClientCommandManager.literal("panel")
					.executes(context -> openPanel(context.getSource())))
				.then(ClientCommandManager.literal("toggle")
					.executes(context -> setScannerEnabled(
						context.getSource(),
						!AhSniperMod.CONFIG_MANAGER.getConfig().scannerEnabled
					)))
				.then(ClientCommandManager.literal("on")
					.executes(context -> setScannerEnabled(context.getSource(), true)))
				.then(ClientCommandManager.literal("off")
					.executes(context -> setScannerEnabled(context.getSource(), false)))
				.then(ClientCommandManager.literal("hud")
					.executes(context -> toggleHud(context.getSource()))
					.then(ClientCommandManager.literal("toggle")
						.executes(context -> toggleHud(context.getSource())))
					.then(ClientCommandManager.literal("on")
						.executes(context -> setHud(context.getSource(), true)))
					.then(ClientCommandManager.literal("off")
						.executes(context -> setHud(context.getSource(), false))))
				.then(ClientCommandManager.literal("alerts")
					.executes(context -> sendAlertsStatus(context.getSource()))
					.then(ClientCommandManager.literal("chat")
						.then(ClientCommandManager.literal("on")
							.executes(context -> setChatAlerts(context.getSource(), true)))
						.then(ClientCommandManager.literal("off")
							.executes(context -> setChatAlerts(context.getSource(), false))))
					.then(ClientCommandManager.literal("sound")
						.then(ClientCommandManager.literal("on")
							.executes(context -> setSoundAlerts(context.getSource(), true)))
						.then(ClientCommandManager.literal("off")
							.executes(context -> setSoundAlerts(context.getSource(), false))))
					.then(ClientCommandManager.literal("cooldown")
						.then(ClientCommandManager.argument("seconds", IntegerArgumentType.integer(5, 300))
							.executes(context -> setAlertCooldown(
								context.getSource(),
								IntegerArgumentType.getInteger(context, "seconds")
							)))))
				.then(ClientCommandManager.literal("webhook")
					.executes(context -> showWebhook(context.getSource()))
					.then(ClientCommandManager.literal("show")
						.executes(context -> showWebhook(context.getSource())))
					.then(ClientCommandManager.literal("clear")
						.executes(context -> clearWebhook(context.getSource())))
					.then(ClientCommandManager.literal("set")
						.then(ClientCommandManager.argument("url", StringArgumentType.greedyString())
							.executes(context -> setWebhook(
								context.getSource(),
								StringArgumentType.getString(context, "url")
							)))))
				.then(ClientCommandManager.literal("minprofit")
					.then(ClientCommandManager.argument("millions", IntegerArgumentType.integer(1, 2000))
						.executes(context -> setMinProfit(
							context.getSource(),
							IntegerArgumentType.getInteger(context, "millions")
						))))
				.then(ClientCommandManager.literal("mingap")
					.then(ClientCommandManager.argument("millions", IntegerArgumentType.integer(1, 5000))
						.executes(context -> setMinGapToNextBin(
							context.getSource(),
							IntegerArgumentType.getInteger(context, "millions")
						))))
				.then(ClientCommandManager.literal("maxbuy")
					.then(ClientCommandManager.argument("millions", IntegerArgumentType.integer(1, 10000))
						.executes(context -> setMaxBuyPrice(
							context.getSource(),
							IntegerArgumentType.getInteger(context, "millions")
						))))
				.then(ClientCommandManager.literal("interval")
					.then(ClientCommandManager.argument("ms", IntegerArgumentType.integer(500, 15000))
						.executes(context -> setPollInterval(
							context.getSource(),
							IntegerArgumentType.getInteger(context, "ms")
						))))
				.then(ClientCommandManager.literal("reload")
					.executes(context -> reloadConfig(context.getSource())))
		));
	}

	private static int sendStatus(FabricClientCommandSource source) {
		AhSniperConfig config = AhSniperMod.CONFIG_MANAGER.getConfig();
		long lastPoll = AhSniperMod.SCANNER_SERVICE.getLastPollEpochMs();
		long polls = AhSniperMod.SCANNER_SERVICE.getTotalPolls();
		String scannerStatus = AhSniperMod.SCANNER_SERVICE.getLastScannerStatus();
		List<AhSniperScannerService.Opportunity> opportunities = AhSniperMod.SCANNER_SERVICE.getLatestOpportunities();
		String lastPollLabel = "never";

		if (lastPoll > 0) {
			long deltaMs = Math.max(0, System.currentTimeMillis() - lastPoll);
			lastPollLabel = String.format(Locale.US, "%.1fs ago", deltaMs / 1000.0d);
		}

		source.sendFeedback(Component.literal("[AH-Sniper] Status").withStyle(ChatFormatting.GOLD));
		source.sendFeedback(Component.literal(
			"Scanner: " + (config.scannerEnabled ? "ON" : "OFF")
				+ " | HUD: " + (config.hudEnabled ? "ON" : "OFF")
		).withStyle(ChatFormatting.YELLOW));
		source.sendFeedback(Component.literal(
			"Filters -> MinProfit: " + config.minProfitMillions + "M, MinGapPrev: " + config.minGapToNextBinMillions + "M, MaxBuy: " + config.maxBuyPriceMillions + "M, Interval: " + config.pollIntervalMs + "ms"
		).withStyle(ChatFormatting.GRAY));
		source.sendFeedback(Component.literal(
			"Alerts -> Chat: " + onOff(config.chatAlertsEnabled)
				+ ", Sound: " + onOff(config.soundAlertsEnabled)
				+ ", Cooldown: " + config.alertCooldownSeconds + "s"
		).withStyle(ChatFormatting.GRAY));
		source.sendFeedback(Component.literal(
			"Webhook: " + (config.discordWebhook.isBlank() ? "not configured" : "configured")
		).withStyle(ChatFormatting.GRAY));
		source.sendFeedback(Component.literal(
			"Runtime -> Polls: " + polls + ", Last poll: " + lastPollLabel + ", Last signal: " + AhSniperMod.SCANNER_SERVICE.getLastOpportunity()
		).withStyle(ChatFormatting.GRAY));
		source.sendFeedback(Component.literal(
			"API -> " + scannerStatus + " | Tracked opportunities: " + opportunities.size()
		).withStyle(ChatFormatting.GRAY));

		if (!opportunities.isEmpty()) {
			AhSniperScannerService.Opportunity top = opportunities.get(0);
			source.sendFeedback(Component.literal(
				"Top -> " + trim(top.itemName, 32) + " +" + formatMillions(top.estimatedProfitCoins)
					+ " @ " + formatMillions(top.buyPriceCoins)
			).withStyle(ChatFormatting.GREEN));
		}

		source.sendFeedback(Component.literal(
			"Commands: /ahsniper panel | /ahsniper alerts | /ahsniper minprofit <M> | /ahsniper mingap <M> | /ahsniper interval <ms>"
		).withStyle(ChatFormatting.DARK_GRAY));
		return 1;
	}

	private static int openPanel(FabricClientCommandSource source) {
		// Deferred to the next client tick: opening a screen synchronously while
		// chat input is still being processed gets immediately overwritten when
		// ChatScreen closes itself right after the command finishes running.
		source.getClient().execute(() -> {
			// 26.2 moved the current-screen accessors from Minecraft onto Minecraft.gui.
			//? if >=26.2
			/*source.getClient().gui.setScreen(new AhSniperConfigScreen(source.getClient().gui.screen()));*/
			//? if <26.2
			source.getClient().setScreen(new AhSniperConfigScreen(source.getClient().screen));
		});
		return 1;
	}

	private static int sendAlertsStatus(FabricClientCommandSource source) {
		AhSniperConfig config = AhSniperMod.CONFIG_MANAGER.getConfig();
		source.sendFeedback(Component.literal(
			"Alerts -> Chat: " + onOff(config.chatAlertsEnabled)
				+ ", Sound: " + onOff(config.soundAlertsEnabled)
				+ ", Cooldown: " + config.alertCooldownSeconds + "s"
		).withStyle(ChatFormatting.AQUA));
		source.sendFeedback(Component.literal(
			"Use: /ahsniper alerts chat on|off | /ahsniper alerts sound on|off | /ahsniper alerts cooldown <seconds>"
		).withStyle(ChatFormatting.DARK_GRAY));
		return 1;
	}

	private static int setScannerEnabled(FabricClientCommandSource source, boolean enabled) {
		AhSniperConfig config = AhSniperMod.CONFIG_MANAGER.getConfig();
		config.scannerEnabled = enabled;
		AhSniperMod.CONFIG_MANAGER.save();

		if (!enabled) {
			AhSniperMod.SCANNER_SERVICE.stop();
		} else if (source.getClient().level != null) {
			AhSniperMod.SCANNER_SERVICE.start(config);
		}

		source.sendFeedback(Component.literal(
			"Scanner " + (enabled ? "enabled" : "disabled")
		).withStyle(enabled ? ChatFormatting.GREEN : ChatFormatting.RED));
		return 1;
	}

	private static int toggleHud(FabricClientCommandSource source) {
		AhSniperConfig config = AhSniperMod.CONFIG_MANAGER.getConfig();
		return setHud(source, !config.hudEnabled);
	}

	private static int setHud(FabricClientCommandSource source, boolean enabled) {
		AhSniperConfig config = AhSniperMod.CONFIG_MANAGER.getConfig();
		config.hudEnabled = enabled;
		AhSniperMod.CONFIG_MANAGER.save();
		source.sendFeedback(Component.literal(
			"HUD " + (enabled ? "enabled" : "disabled")
		).withStyle(enabled ? ChatFormatting.GREEN : ChatFormatting.RED));
		return 1;
	}

	private static int setChatAlerts(FabricClientCommandSource source, boolean enabled) {
		AhSniperConfig config = AhSniperMod.CONFIG_MANAGER.getConfig();
		config.chatAlertsEnabled = enabled;
		AhSniperMod.CONFIG_MANAGER.save();
		source.sendFeedback(Component.literal(
			"Chat alerts " + (enabled ? "enabled" : "disabled")
		).withStyle(enabled ? ChatFormatting.GREEN : ChatFormatting.RED));
		return 1;
	}

	private static int setSoundAlerts(FabricClientCommandSource source, boolean enabled) {
		AhSniperConfig config = AhSniperMod.CONFIG_MANAGER.getConfig();
		config.soundAlertsEnabled = enabled;
		AhSniperMod.CONFIG_MANAGER.save();
		source.sendFeedback(Component.literal(
			"Sound alerts " + (enabled ? "enabled" : "disabled")
		).withStyle(enabled ? ChatFormatting.GREEN : ChatFormatting.RED));
		return 1;
	}

	private static int setAlertCooldown(FabricClientCommandSource source, int seconds) {
		AhSniperConfig config = AhSniperMod.CONFIG_MANAGER.getConfig();
		config.alertCooldownSeconds = seconds;
		AhSniperMod.CONFIG_MANAGER.save();
		source.sendFeedback(Component.literal(
			"Alert cooldown set to " + seconds + "s"
		).withStyle(ChatFormatting.AQUA));
		return 1;
	}

	private static int showWebhook(FabricClientCommandSource source) {
		AhSniperConfig config = AhSniperMod.CONFIG_MANAGER.getConfig();
		if (config.discordWebhook.isBlank()) {
			source.sendFeedback(Component.literal("Webhook not configured.").withStyle(ChatFormatting.GRAY));
			source.sendFeedback(Component.literal("Use: /ahsniper webhook set <url>").withStyle(ChatFormatting.DARK_GRAY));
			return 1;
		}

		source.sendFeedback(Component.literal("Webhook configured: " + maskWebhook(config.discordWebhook)).withStyle(ChatFormatting.GREEN));
		return 1;
	}

	private static int setWebhook(FabricClientCommandSource source, String url) {
		String cleaned = url == null ? "" : url.trim();
		if (cleaned.isBlank()) {
			source.sendFeedback(Component.literal("Webhook URL cannot be empty.").withStyle(ChatFormatting.RED));
			return 0;
		}
		if (!cleaned.startsWith("https://")) {
			source.sendFeedback(Component.literal("Webhook URL must start with https://").withStyle(ChatFormatting.RED));
			return 0;
		}

		AhSniperConfig config = AhSniperMod.CONFIG_MANAGER.getConfig();
		config.discordWebhook = cleaned;
		AhSniperMod.CONFIG_MANAGER.save();

		source.sendFeedback(Component.literal("Discord webhook configured.").withStyle(ChatFormatting.GREEN));
		source.sendFeedback(Component.literal("Use /ahsniper webhook show to verify.").withStyle(ChatFormatting.DARK_GRAY));
		return 1;
	}

	private static int clearWebhook(FabricClientCommandSource source) {
		AhSniperConfig config = AhSniperMod.CONFIG_MANAGER.getConfig();
		config.discordWebhook = "";
		AhSniperMod.CONFIG_MANAGER.save();
		source.sendFeedback(Component.literal("Discord webhook cleared.").withStyle(ChatFormatting.YELLOW));
		return 1;
	}

	private static int setMinProfit(FabricClientCommandSource source, int millions) {
		AhSniperConfig config = AhSniperMod.CONFIG_MANAGER.getConfig();
		config.minProfitMillions = millions;
		AhSniperMod.CONFIG_MANAGER.save();
		source.sendFeedback(Component.literal(
			"Min profit set to " + millions + "M"
		).withStyle(ChatFormatting.AQUA));
		return 1;
	}

	private static int setMinGapToNextBin(FabricClientCommandSource source, int millions) {
		AhSniperConfig config = AhSniperMod.CONFIG_MANAGER.getConfig();
		config.minGapToNextBinMillions = millions;
		AhSniperMod.CONFIG_MANAGER.save();
		source.sendFeedback(Component.literal(
			"Min gap vs previous cheapest set to " + millions + "M"
		).withStyle(ChatFormatting.AQUA));
		return 1;
	}

	private static int setMaxBuyPrice(FabricClientCommandSource source, int millions) {
		AhSniperConfig config = AhSniperMod.CONFIG_MANAGER.getConfig();
		config.maxBuyPriceMillions = millions;
		AhSniperMod.CONFIG_MANAGER.save();
		source.sendFeedback(Component.literal(
			"Max buy price set to " + millions + "M"
		).withStyle(ChatFormatting.AQUA));
		return 1;
	}

	private static int setPollInterval(FabricClientCommandSource source, int milliseconds) {
		AhSniperConfig config = AhSniperMod.CONFIG_MANAGER.getConfig();
		config.pollIntervalMs = milliseconds;
		AhSniperMod.CONFIG_MANAGER.save();

		if (config.scannerEnabled && source.getClient().level != null) {
			AhSniperMod.SCANNER_SERVICE.restart(config);
		}

		source.sendFeedback(Component.literal(
			"Poll interval set to " + milliseconds + "ms"
		).withStyle(ChatFormatting.AQUA));
		return 1;
	}

	private static int reloadConfig(FabricClientCommandSource source) {
		boolean scannerWasRunning = AhSniperMod.SCANNER_SERVICE.isRunning();

		AhSniperMod.CONFIG_MANAGER.load();
		AhSniperConfig config = AhSniperMod.CONFIG_MANAGER.getConfig();

		if (source.getClient().level != null) {
			if (config.scannerEnabled) {
				if (scannerWasRunning) {
					AhSniperMod.SCANNER_SERVICE.restart(config);
				} else {
					AhSniperMod.SCANNER_SERVICE.start(config);
				}
			} else {
				AhSniperMod.SCANNER_SERVICE.stop();
			}
		}

		source.sendFeedback(Component.literal("Config reloaded from disk.").withStyle(ChatFormatting.GREEN));
		return 1;
	}

	private static String onOff(boolean enabled) {
		return enabled ? "ON" : "OFF";
	}

	private static String maskWebhook(String webhook) {
		if (webhook == null || webhook.isBlank()) {
			return "not configured";
		}
		if (webhook.length() <= 20) {
			return "********";
		}
		return webhook.substring(0, 18) + "...";
	}

	private static String formatMillions(long coins) {
		return String.format(Locale.US, "%.1fM", coins / 1_000_000.0d);
	}

	private static String trim(String value, int maxLen) {
		if (value == null || value.isBlank()) {
			return "unknown";
		}
		if (value.length() <= maxLen) {
			return value;
		}
		return value.substring(0, maxLen - 1) + "...";
	}
}
