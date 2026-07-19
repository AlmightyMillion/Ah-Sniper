package ing.meowdd.ahsniper.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import ing.meowdd.ahsniper.AhSniperMod;

public class AhSniperConfigManager {
	private static final Gson GSON = new GsonBuilder()
		.setPrettyPrinting()
		.disableHtmlEscaping()
		.create();

	private final Path configPath;
	private AhSniperConfig config = new AhSniperConfig();

	public AhSniperConfigManager(Path configPath) {
		this.configPath = configPath;
	}

	public synchronized Path getConfigPath() {
		return configPath;
	}

	public synchronized AhSniperConfig getConfig() {
		return config;
	}

	public synchronized void load() {
		if (!Files.exists(configPath)) {
			config = new AhSniperConfig();
			return;
		}

		try (BufferedReader reader = Files.newBufferedReader(configPath)) {
			AhSniperConfig loaded = GSON.fromJson(reader, AhSniperConfig.class);
			config = loaded == null ? new AhSniperConfig() : loaded;
			sanitize(config);
		} catch (Exception e) {
			AhSniperMod.LOGGER.error("[AH-Sniper] Failed to read config, using defaults.", e);
			config = new AhSniperConfig();
		}
	}

	public synchronized void save() {
		sanitize(config);

		try {
			Files.createDirectories(configPath.getParent());
		} catch (IOException e) {
			AhSniperMod.LOGGER.error("[AH-Sniper] Failed to create config directory.", e);
			return;
		}

		try (BufferedWriter writer = Files.newBufferedWriter(configPath)) {
			GSON.toJson(config, writer);
			AhSniperMod.LOGGER.info(
				"[AH-Sniper] Config saved to {} (scanner={}, hud={}, minProfit={}M, webhookSet={}).",
				configPath,
				config.scannerEnabled,
				config.hudEnabled,
				config.minProfitMillions,
				!config.discordWebhook.isBlank()
			);
		} catch (Exception e) {
			AhSniperMod.LOGGER.error("[AH-Sniper] Failed to write config.", e);
		}
	}

	private static void sanitize(AhSniperConfig cfg) {
		if (cfg.minProfitMillions < 1) {
			cfg.minProfitMillions = 1;
		}
		if (cfg.minGapToNextBinMillions < 1) {
			cfg.minGapToNextBinMillions = 1;
		}
		if (cfg.minGapToNextBinMillions > 5000) {
			cfg.minGapToNextBinMillions = 5000;
		}
		if (cfg.maxBuyPriceMillions < 1) {
			cfg.maxBuyPriceMillions = 1;
		}
		if (cfg.pollIntervalMs < 500) {
			cfg.pollIntervalMs = 500;
		}
		if (cfg.pollIntervalMs > 15000) {
			cfg.pollIntervalMs = 15000;
		}
		if (cfg.alertCooldownSeconds < 5) {
			cfg.alertCooldownSeconds = 5;
		}
		if (cfg.alertCooldownSeconds > 300) {
			cfg.alertCooldownSeconds = 300;
		}
		if (cfg.discordWebhook == null) {
			cfg.discordWebhook = "";
		}
	}
}
