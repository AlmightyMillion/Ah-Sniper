package ing.meowdd.ahsniper;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import ing.meowdd.ahsniper.config.AhSniperConfig;
import ing.meowdd.ahsniper.scanner.AhSniperScannerService;
import ing.meowdd.ahsniper.ui.AhSniperConfigScreen;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
//? if >=26.1
/*import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;*/
//? if <26.1
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import org.lwjgl.glfw.GLFW;

public class AhSniperModClient implements ClientModInitializer {
	private static final HttpClient DISCORD_HTTP = HttpClient.newBuilder()
		.connectTimeout(Duration.ofSeconds(5))
		.build();
	private static final KeyMapping.Category KEY_CATEGORY = KeyMapping.Category.register(
		Identifier.fromNamespaceAndPath(AhSniperMod.MOD_ID, "controls")
	);
	private static KeyMapping openPanelKey;

	// 26.1+ split Player#displayClientMessage(Component, boolean) into two
	// separate methods; this shim keeps every call site below unchanged.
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

	@Override
	public void onInitializeClient() {
		AhSniperMod.LOGGER.info("[AH-Sniper] Client initialized.");
		AhSniperClientCommands.register();
		AhSniperHudOverlay.register();
		//? if >=26.1
		/*openPanelKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(*/
		//? if <26.1
		openPanelKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
			"key.ahsniper.open_panel",
			InputConstants.Type.KEYSYM,
			GLFW.GLFW_KEY_P,
			KEY_CATEGORY
		));
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (openPanelKey.consumeClick()) {
				// 26.2 moved the current-screen accessors from Minecraft onto Minecraft.gui.
				//? if >=26.2
				/*client.gui.setScreen(new AhSniperConfigScreen(client.gui.screen()));*/
				//? if <26.2
				client.setScreen(new AhSniperConfigScreen(client.screen));
			}
		});
		AhSniperMod.SCANNER_SERVICE.setAlertListener(AhSniperModClient::handleOpportunities);

		// Visible in-game confirmation so you don't need to inspect logs.
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> client.execute(() -> {
			if (client.player == null) {
				return;
			}

			if (AhSniperMod.CONFIG_MANAGER.getConfig().scannerEnabled) {
				AhSniperMod.SCANNER_SERVICE.start(AhSniperMod.CONFIG_MANAGER.getConfig());
			} else {
				AhSniperMod.SCANNER_SERVICE.stop();
			}

			sendMessage(
				client.player,
				Component.literal("[AH-Sniper] Loaded successfully.")
					.withStyle(ChatFormatting.GOLD),
				false
			);
			sendMessage(
				client.player,
				Component.literal("AH-Sniper active")
					.withStyle(ChatFormatting.GREEN),
				true
			);
			sendMessage(
				client.player,
				Component.literal("Command: /ahsniper")
					.withStyle(ChatFormatting.YELLOW),
				false
			);
			sendMessage(
				client.player,
				Component.literal("Panel: /ahsniper panel or press P")
					.withStyle(ChatFormatting.AQUA),
				false
			);
		}));

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> AhSniperMod.SCANNER_SERVICE.stop());
	}

	private static void handleOpportunities(List<AhSniperScannerService.Opportunity> opportunities) {
		if (opportunities == null || opportunities.isEmpty()) {
			return;
		}

		AhSniperConfig config = AhSniperMod.CONFIG_MANAGER.getConfig();
		if (!config.chatAlertsEnabled && !config.soundAlertsEnabled && config.discordWebhook.isBlank()) {
			return;
		}

		Minecraft client = Minecraft.getInstance();
		if (client != null) {
			client.execute(() -> {
				if (client.player == null) {
					return;
				}

				if (config.soundAlertsEnabled) {
					client.player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.85f, 1.22f);
				}

				if (config.chatAlertsEnabled) {
					int shown = Math.min(2, opportunities.size());
					for (int i = 0; i < shown; i++) {
						AhSniperScannerService.Opportunity opportunity = opportunities.get(i);
						sendMessage(client.player, buildOpportunityMessage(opportunity), false);
					}
				}
			});
		}

		if (!config.discordWebhook.isBlank()) {
			sendDiscordWebhook(config.discordWebhook, opportunities.get(0));
		}
	}

	private static void sendDiscordWebhook(String webhookUrl, AhSniperScannerService.Opportunity opportunity) {
		try {
			JsonObject embed = new JsonObject();
			embed.addProperty("title", "AH-Sniper Opportunity");
			embed.addProperty(
				"description",
				trim(opportunity.itemName, 90)
					+ " | Profit +" + formatMillions(opportunity.estimatedProfitCoins)
					+ " | Buy " + formatMillions(opportunity.buyPriceCoins)
			);
			embed.addProperty("color", 5763719);

			JsonArray embeds = new JsonArray();
			embeds.add(embed);

			JsonObject payload = new JsonObject();
			payload.addProperty("username", "AH-Sniper");
			payload.add("embeds", embeds);

			HttpRequest request = HttpRequest.newBuilder(URI.create(webhookUrl.trim()))
				.timeout(Duration.ofSeconds(6))
				.header("Content-Type", "application/json")
				.header("User-Agent", "AH-Sniper-Fabric-Mod")
				.POST(HttpRequest.BodyPublishers.ofString(payload.toString()))
				.build();

			DISCORD_HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString())
				.thenAccept(response -> {
					// java.net.http never throws for non-2xx responses, so a rejected
					// or malformed webhook (bad URL, revoked token, rate limit, ...)
					// was previously swallowed here without any visible warning.
					if (response.statusCode() < 200 || response.statusCode() >= 300) {
						AhSniperMod.LOGGER.warn(
							"[AH-Sniper] Discord webhook rejected (HTTP {}): {}",
							response.statusCode(),
							response.body()
						);
					}
				})
				.exceptionally(error -> {
					AhSniperMod.LOGGER.warn("[AH-Sniper] Discord webhook failed: {}", error.getMessage());
					return null;
				});
		} catch (Exception error) {
			AhSniperMod.LOGGER.warn("[AH-Sniper] Invalid webhook URL or payload: {}", error.getMessage());
		}
	}

	private static MutableComponent buildOpportunityMessage(AhSniperScannerService.Opportunity opportunity) {
		MutableComponent root = Component.literal("");
		String buy = formatMillions(opportunity.buyPriceCoins);
		String prev = formatMillions(opportunity.referencePriceCoins);
		String gap = formatMillions(opportunity.estimatedProfitCoins);

		root.append(Component.literal("[AH-Sniper] ").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
		root.append(Component.literal(trim(opportunity.itemName, 34)).withStyle(ChatFormatting.GOLD));
		root.append(Component.literal(" | ").withStyle(ChatFormatting.DARK_GRAY));
		root.append(Component.literal("Buy ").withStyle(ChatFormatting.GRAY));
		root.append(Component.literal(buy).withStyle(ChatFormatting.GOLD));
		root.append(Component.literal(" | ").withStyle(ChatFormatting.DARK_GRAY));
		root.append(Component.literal("Prev Min ").withStyle(ChatFormatting.GRAY));
		root.append(Component.literal(prev).withStyle(ChatFormatting.AQUA));
		root.append(Component.literal(" | ").withStyle(ChatFormatting.DARK_GRAY));
		root.append(Component.literal("Gap ").withStyle(ChatFormatting.GRAY));
		root.append(Component.literal("+" + gap + " ").withStyle(ChatFormatting.GREEN));

		MutableComponent clickPart = Component.literal("[CLICK TO BUY]")
			.withStyle(style -> style
				.withColor(ChatFormatting.GREEN)
				.withBold(true)
				.withUnderlined(true)
			);

		String uuid = opportunity.auctionUuid == null ? "" : opportunity.auctionUuid.trim();
		if (!uuid.isBlank()) {
			clickPart = clickPart.withStyle(style -> style
				.withClickEvent(new ClickEvent.RunCommand("/viewauction " + uuid))
				.withHoverEvent(new HoverEvent.ShowText(
					Component.literal(
						"Open /viewauction " + uuid
							+ "\nBuy: " + buy
							+ "\nPrev: " + prev
							+ "\nGap: +" + gap
					).withStyle(ChatFormatting.YELLOW)
				))
			);
		} else {
			clickPart = clickPart.withStyle(style -> style
				.withClickEvent(new ClickEvent.SuggestCommand("/ah"))
				.withHoverEvent(new HoverEvent.ShowText(
					Component.literal("Auction ID unavailable").withStyle(ChatFormatting.RED)
				))
			);
		}

		root.append(clickPart);
		return root;
	}

	private static String formatMillions(long coins) {
		return String.format(Locale.US, "%.1fM", coins / 1_000_000.0d);
	}

	private static String formatCoins(long coins) {
		return String.format(Locale.US, "%,d", Math.max(0L, coins));
	}

	private static String trim(String value, int maxLen) {
		if (value == null || value.isBlank()) {
			return "unknown";
		}
		if (value.length() <= maxLen) {
			return value;
		}
		return value.substring(0, maxLen - 3) + "...";
	}
}
