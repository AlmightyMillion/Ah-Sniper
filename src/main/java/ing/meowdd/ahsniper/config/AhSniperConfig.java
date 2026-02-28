package ing.meowdd.ahsniper.config;

public class AhSniperConfig {
	public boolean scannerEnabled = true;
	public boolean hudEnabled = true;
	public boolean chatAlertsEnabled = true;
	public boolean soundAlertsEnabled = true;

	// Core filter defaults (v1 scaffold).
	public int minProfitMillions = 25;
	public int minGapToNextBinMillions = 30;
	public int maxBuyPriceMillions = 2500;
	public int pollIntervalMs = 1800;
	public int alertCooldownSeconds = 20;

	// Optional Discord relay integration.
	public String discordWebhook = "";
}
