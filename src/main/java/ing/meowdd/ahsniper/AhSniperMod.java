package ing.meowdd.ahsniper;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import ing.meowdd.ahsniper.config.AhSniperConfigManager;
import ing.meowdd.ahsniper.scanner.AhSniperScannerService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class AhSniperMod implements ModInitializer {
	public static final String MOD_ID = "ahsniper";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
	public static final AhSniperConfigManager CONFIG_MANAGER = new AhSniperConfigManager(
		FabricLoader.getInstance().getConfigDir().resolve("ahsniper.json")
	);
	public static final AhSniperScannerService SCANNER_SERVICE = new AhSniperScannerService();

	@Override
	public void onInitialize() {
		CONFIG_MANAGER.load();
		CONFIG_MANAGER.save();

		LOGGER.info("[AH-Sniper] Core mod initialized.");
		LOGGER.info("[AH-Sniper] Config path: {}", CONFIG_MANAGER.getConfigPath());
	}
}
