package ing.meowdd.ahsniper.scanner;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import ing.meowdd.ahsniper.AhSniperMod;
import ing.meowdd.ahsniper.config.AhSniperConfig;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class AhSniperScannerService {
	private static final String AUCTIONS_PAGE_URI = "https://api.hypixel.net/v2/skyblock/auctions?page=%d";
	private static final int MAX_EMITTED_ALERTS_PER_POLL = 3;
	private static final int MAX_OPPORTUNITIES = 8;
	private static final int MAX_TRACKED_IDS = 9000;
	private static final int MAX_PAGES_SAFETY_LIMIT = 140;
	private static final Pattern COLOR_CODE_PATTERN = Pattern.compile("§.");
	private static final Pattern STAR_SUFFIX_PATTERN = Pattern.compile("\\s*[✪✫➊➋➌➍➎]+\\s*$");
	private static final Pattern LEADING_DECOR_PATTERN = Pattern.compile("^[^\\p{Alnum}]+\\s*");
	private static final Pattern ROMAN_SUFFIX_PATTERN = Pattern.compile("\\s+[IVXLCM]+$", Pattern.CASE_INSENSITIVE);
	private static final Pattern ABILITY_PATTERN = Pattern.compile("Ability:\\s*([^\\r\\n]+?)(?:\\s{2,}|$)", Pattern.CASE_INSENSITIVE);

	private final ScheduledExecutorService scheduler;
	private final HttpClient httpClient;
	private final AtomicBoolean running = new AtomicBoolean(false);
	private final Map<String, Long> notifiedAuctions = new HashMap<>();

	private ScheduledFuture<?> task;
	private volatile long totalPolls;
	private volatile long lastPollEpochMs;
	private volatile String lastOpportunity = "none";
	private volatile String lastScannerStatus = "idle";
	private volatile List<Opportunity> latestOpportunities = List.of();
	private volatile AlertListener alertListener = opportunities -> {
	};
	private volatile long lastMarketSnapshotId;
	private volatile int lastMarketPages;
	private volatile long lastMarketRefreshEpochMs;
	private volatile Map<String, Long> cachedCheapestByVariant = Map.of();
	private volatile List<AuctionRow> cachedAuctions = List.of();
	private volatile Set<String> baselineAuctionIds = Set.of();
	private volatile Map<String, Long> baselineCheapestByVariant = Map.of();
	private volatile boolean baselineReady;

	public AhSniperScannerService() {
		ThreadFactory factory = runnable -> {
			Thread thread = new Thread(runnable, "AH-Sniper-Scanner");
			thread.setDaemon(true);
			return thread;
		};
		this.scheduler = Executors.newSingleThreadScheduledExecutor(factory);
		this.httpClient = HttpClient.newBuilder()
			.connectTimeout(Duration.ofSeconds(6))
			.build();
	}

	public synchronized boolean isRunning() {
		return running.get();
	}

	public synchronized long getTotalPolls() {
		return totalPolls;
	}

	public synchronized long getLastPollEpochMs() {
		return lastPollEpochMs;
	}

	public synchronized String getLastOpportunity() {
		return lastOpportunity;
	}

	public synchronized String getLastScannerStatus() {
		return lastScannerStatus;
	}

	public synchronized List<Opportunity> getLatestOpportunities() {
		return List.copyOf(latestOpportunities);
	}

	public synchronized void setAlertListener(AlertListener listener) {
		alertListener = listener == null ? opportunities -> {
		} : listener;
	}

	public synchronized void start(AhSniperConfig config) {
		if (running.get()) {
			return;
		}

		long intervalMs = Math.max(1000, config.pollIntervalMs);
		task = scheduler.scheduleWithFixedDelay(this::pollHypixelAuctions, 0, intervalMs, TimeUnit.MILLISECONDS);
		running.set(true);
		AhSniperMod.LOGGER.info("[AH-Sniper] Scanner started ({} ms delay).", intervalMs);
	}

	public synchronized void stop() {
		if (!running.get()) {
			return;
		}

		if (task != null) {
			task.cancel(false);
			task = null;
		}

		running.set(false);
		lastScannerStatus = "stopped";
		notifiedAuctions.clear();
		latestOpportunities = List.of();
		baselineReady = false;
		baselineAuctionIds = Set.of();
		baselineCheapestByVariant = Map.of();
		cachedAuctions = List.of();
		cachedCheapestByVariant = Map.of();
		AhSniperMod.LOGGER.info("[AH-Sniper] Scanner stopped.");
	}

	public synchronized void restart(AhSniperConfig config) {
		stop();
		start(config);
	}

	private void pollHypixelAuctions() {
		long now = System.currentTimeMillis();
		AhSniperConfig config = AhSniperMod.CONFIG_MANAGER.getConfig();
		long minProfitCoins = Math.max(1, config.minProfitMillions) * 1_000_000L;
		long minGapToNextBinCoins = Math.max(1, config.minGapToNextBinMillions) * 1_000_000L;
		long requiredUndercutCoins = Math.max(minProfitCoins, minGapToNextBinCoins);
		long maxBuyCoins = Math.max(1, config.maxBuyPriceMillions) * 1_000_000L;
		List<Opportunity> opportunities = List.of();
		List<Opportunity> alertsToEmit = List.of();
		AlertListener listenerSnapshot;
		DetectionResult detection = null;
		String status;

		try {
			MarketSnapshot snapshot = loadMarketSnapshot(now);
			Set<String> baselineIdsSnapshot;
			Map<String, Long> baselineCheapestSnapshot;
			boolean baselineReadySnapshot;
			synchronized (this) {
				baselineIdsSnapshot = baselineAuctionIds;
				baselineCheapestSnapshot = baselineCheapestByVariant;
				baselineReadySnapshot = baselineReady;
			}

			detection = detectOpportunities(
				snapshot.auctions,
				snapshot.cheapestByVariant,
				baselineIdsSnapshot,
				baselineCheapestSnapshot,
				baselineReadySnapshot,
				requiredUndercutCoins,
				maxBuyCoins,
				now
			);
			opportunities = detection.opportunities;
			if (!detection.baselineWasReady) {
				status = String.format(
					Locale.US,
					"warmup | auctions %d | variants %d | pages %d | %s",
					snapshot.auctions.size(),
					snapshot.cheapestByVariant.size(),
					snapshot.totalPages,
					snapshot.refreshed ? "refreshed" : "cached"
				);
			} else {
				status = String.format(
					Locale.US,
					"ok %d opp | new %d | variants %d | pages %d | %s",
					opportunities.size(),
					detection.newAuctionCount,
					snapshot.cheapestByVariant.size(),
					snapshot.totalPages,
					snapshot.refreshed ? "refreshed" : "cached"
				);
			}
		} catch (Exception refreshError) {
			MarketSnapshot fallback = getCachedSnapshotFallback();
			if (fallback != null) {
				Set<String> baselineIdsSnapshot;
				Map<String, Long> baselineCheapestSnapshot;
				boolean baselineReadySnapshot;
				synchronized (this) {
					baselineIdsSnapshot = baselineAuctionIds;
					baselineCheapestSnapshot = baselineCheapestByVariant;
					baselineReadySnapshot = baselineReady;
				}

				detection = detectOpportunities(
					fallback.auctions,
					fallback.cheapestByVariant,
					baselineIdsSnapshot,
					baselineCheapestSnapshot,
					baselineReadySnapshot,
					requiredUndercutCoins,
					maxBuyCoins,
					now
				);
				opportunities = detection.opportunities;
				if (!detection.baselineWasReady) {
					status = String.format(
						Locale.US,
						"warmup cache | auctions %d | variants %d | pages %d",
						fallback.auctions.size(),
						fallback.cheapestByVariant.size(),
						fallback.totalPages
					);
				} else {
					status = String.format(
						Locale.US,
						"degraded cache | opp %d | new %d | variants %d | pages %d",
						opportunities.size(),
						detection.newAuctionCount,
						fallback.cheapestByVariant.size(),
						fallback.totalPages
					);
				}
				AhSniperMod.LOGGER.debug("[AH-Sniper] Refresh failed, using cached market snapshot.", refreshError);
			} else {
				status = "error: " + compactError(refreshError.getMessage());
				AhSniperMod.LOGGER.debug("[AH-Sniper] Poll failed", refreshError);
			}
		}

		synchronized (this) {
			totalPolls++;
			lastPollEpochMs = now;
			latestOpportunities = opportunities;
			lastScannerStatus = status;
			if (detection != null) {
				baselineAuctionIds = detection.currentAuctionIds;
				baselineCheapestByVariant = detection.currentCheapestByVariant;
				baselineReady = true;
			}
			alertsToEmit = collectFreshAlertsLocked(opportunities, now, config.alertCooldownSeconds);
			listenerSnapshot = alertListener;

			if (!opportunities.isEmpty()) {
				Opportunity top = opportunities.get(0);
				lastOpportunity = top.itemName + " +" + formatMillions(top.estimatedProfitCoins);
			} else if (status.startsWith("ok") || status.startsWith("degraded")) {
				lastOpportunity = "none";
			}
		}

		if (!alertsToEmit.isEmpty()) {
			try {
				listenerSnapshot.onOpportunities(alertsToEmit);
			} catch (Exception e) {
				AhSniperMod.LOGGER.debug("[AH-Sniper] Alert listener failed", e);
			}
		}
	}

	private MarketSnapshot loadMarketSnapshot(long now) throws IOException, InterruptedException {
		PagePayload pageZero = fetchAuctionsPage(0);
		long snapshotId = pageZero.lastUpdated;
		int totalPages = Math.max(1, Math.min(MAX_PAGES_SAFETY_LIMIT, pageZero.totalPages));

		MarketSnapshot cached = getCachedSnapshotFallback();
		if (cached != null && cached.snapshotId == snapshotId) {
			return cached;
		}

		List<AuctionRow> auctions = new ArrayList<>(parseAuctionRows(pageZero.auctions));
		for (int page = 1; page < totalPages; page++) {
			PagePayload payload = fetchAuctionsPage(page);
			auctions.addAll(parseAuctionRows(payload.auctions));
		}

		Map<String, Long> cheapestByVariant = computeCheapestByVariant(auctions);
		MarketSnapshot refreshed = new MarketSnapshot(
			snapshotId,
			totalPages,
			List.copyOf(auctions),
			Map.copyOf(cheapestByVariant),
			true
		);

		synchronized (this) {
			lastMarketSnapshotId = snapshotId;
			lastMarketPages = totalPages;
			lastMarketRefreshEpochMs = now;
			cachedAuctions = refreshed.auctions;
			cachedCheapestByVariant = refreshed.cheapestByVariant;
		}

		return refreshed;
	}

	private synchronized MarketSnapshot getCachedSnapshotFallback() {
		if (cachedAuctions.isEmpty()) {
			return null;
		}
		return new MarketSnapshot(
			lastMarketSnapshotId,
			lastMarketPages,
			cachedAuctions,
			cachedCheapestByVariant,
			false
		);
	}

	private PagePayload fetchAuctionsPage(int page) throws IOException, InterruptedException {
		URI uri = URI.create(String.format(Locale.US, AUCTIONS_PAGE_URI, Math.max(0, page)));
		HttpRequest request = HttpRequest.newBuilder(uri)
			.timeout(Duration.ofSeconds(10))
			.header("User-Agent", "AH-Sniper-Mod/1.0")
			.GET()
			.build();

		HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
		if (response.statusCode() != 200) {
			throw new IOException("HTTP " + response.statusCode());
		}

		JsonObject root = JsonParser.parseString(response.body()).getAsJsonObject();
		if (!root.has("success") || !root.get("success").getAsBoolean()) {
			throw new IOException("Hypixel API response success=false");
		}
		if (!root.has("auctions") || !root.get("auctions").isJsonArray()) {
			throw new IOException("Hypixel API response missing auctions array");
		}

		int totalPages = getIntOr(root, "totalPages", 1);
		long lastUpdated = getLongOr(root, "lastUpdated", 0L);
		return new PagePayload(totalPages, lastUpdated, root.getAsJsonArray("auctions"));
	}

	private List<AuctionRow> parseAuctionRows(JsonArray auctions) {
		List<AuctionRow> rows = new ArrayList<>();
		for (JsonElement element : auctions) {
			if (!element.isJsonObject()) {
				continue;
			}

			JsonObject auction = element.getAsJsonObject();
			if (!auction.has("bin") || !auction.get("bin").getAsBoolean()) {
				continue;
			}

			long buyPrice = getLongOr(auction, "starting_bid", -1);
			if (buyPrice <= 0) {
				continue;
			}

			String itemName = getStringOr(auction, "item_name", "Unknown Item");
			String auctionUuid = getStringOr(auction, "uuid", "");
			String variantKey = buildVariantKey(auction, itemName);
			long startEpochMs = getLongOr(auction, "start", 0L);
			if (variantKey.isBlank()) {
				continue;
			}

			rows.add(new AuctionRow(auctionUuid, itemName, variantKey, buyPrice, startEpochMs));
		}
		return rows;
	}

	private Map<String, Long> computeCheapestByVariant(List<AuctionRow> auctions) {
		Map<String, Long> cheapest = new HashMap<>();
		for (AuctionRow row : auctions) {
			if (row.buyPriceCoins <= 0) {
				continue;
			}

			Long current = cheapest.get(row.variantKey);
			if (current == null || row.buyPriceCoins < current) {
				cheapest.put(row.variantKey, row.buyPriceCoins);
			}
		}
		return cheapest;
	}

	private DetectionResult detectOpportunities(
		List<AuctionRow> auctions,
		Map<String, Long> currentCheapestByVariant,
		Set<String> previousAuctionIds,
		Map<String, Long> previousCheapestByVariant,
		boolean baselineWasReady,
		long requiredUndercutCoins,
		long maxBuyCoins,
		long now
	) {
		Set<String> currentAuctionIds = new HashSet<>(Math.max(16, auctions.size() * 2));
		for (AuctionRow row : auctions) {
			if (row.auctionUuid != null && !row.auctionUuid.isBlank()) {
				currentAuctionIds.add(row.auctionUuid);
			}
		}

		if (!baselineWasReady || previousAuctionIds.isEmpty() || previousCheapestByVariant.isEmpty()) {
			return new DetectionResult(
				List.of(),
				Set.copyOf(currentAuctionIds),
				Map.copyOf(currentCheapestByVariant),
				0,
				false
			);
		}

		List<AuctionRow> newRows = new ArrayList<>();
		for (AuctionRow row : auctions) {
			if (row.auctionUuid == null || row.auctionUuid.isBlank()) {
				continue;
			}
			if (!previousAuctionIds.contains(row.auctionUuid)) {
				newRows.add(row);
			}
		}

		if (newRows.isEmpty()) {
			return new DetectionResult(
				List.of(),
				Set.copyOf(currentAuctionIds),
				Map.copyOf(currentCheapestByVariant),
				0,
				true
			);
		}

		newRows.sort(Comparator
			.comparingLong((AuctionRow row) -> row.startEpochMs)
			.thenComparingLong(row -> row.buyPriceCoins));

		Map<String, Long> workingCheapest = new HashMap<>(previousCheapestByVariant);
		Map<String, Opportunity> bestByVariant = new HashMap<>();
		for (AuctionRow row : newRows) {
			if (row.buyPriceCoins <= 0 || row.buyPriceCoins > maxBuyCoins) {
				continue;
			}

			long previousCheapest = workingCheapest.getOrDefault(row.variantKey, Long.MAX_VALUE);
			if (previousCheapest != Long.MAX_VALUE && row.buyPriceCoins < previousCheapest) {
				long undercutCoins = previousCheapest - row.buyPriceCoins;
				if (undercutCoins >= requiredUndercutCoins) {
					Opportunity current = new Opportunity(
						row.auctionUuid,
						row.variantKey,
						row.itemName,
						row.buyPriceCoins,
						previousCheapest,
						undercutCoins,
						now
					);

					Opportunity previous = bestByVariant.get(row.variantKey);
					if (previous == null || current.estimatedProfitCoins > previous.estimatedProfitCoins) {
						bestByVariant.put(row.variantKey, current);
					}
				}
			}

			if (row.buyPriceCoins < previousCheapest) {
				workingCheapest.put(row.variantKey, row.buyPriceCoins);
			}
		}

		List<Opportunity> sorted = new ArrayList<>(bestByVariant.values());
		sorted.sort((a, b) -> Long.compare(b.estimatedProfitCoins, a.estimatedProfitCoins));
		if (sorted.size() > MAX_OPPORTUNITIES) {
			sorted = new ArrayList<>(sorted.subList(0, MAX_OPPORTUNITIES));
		}
		return new DetectionResult(
			List.copyOf(sorted),
			Set.copyOf(currentAuctionIds),
			Map.copyOf(currentCheapestByVariant),
			newRows.size(),
			true
		);
	}

	private List<Opportunity> collectFreshAlertsLocked(List<Opportunity> opportunities, long now, int cooldownSeconds) {
		long cooldownMs = Math.max(5, cooldownSeconds) * 1000L;
		notifiedAuctions.entrySet().removeIf(entry -> (now - entry.getValue()) > cooldownMs);

		List<Opportunity> fresh = new ArrayList<>();
		for (Opportunity opportunity : opportunities) {
			String key = alertKey(opportunity);
			Long lastAlert = notifiedAuctions.get(key);
			if (lastAlert != null && (now - lastAlert) < cooldownMs) {
				continue;
			}

			notifiedAuctions.put(key, now);
			fresh.add(opportunity);
			if (fresh.size() >= MAX_EMITTED_ALERTS_PER_POLL) {
				break;
			}
		}

		if (notifiedAuctions.size() > MAX_TRACKED_IDS) {
			int overflow = notifiedAuctions.size() - MAX_TRACKED_IDS;
			Iterator<Map.Entry<String, Long>> iterator = notifiedAuctions.entrySet().iterator();
			while (iterator.hasNext() && overflow > 0) {
				iterator.next();
				iterator.remove();
				overflow--;
			}
		}

		return fresh;
	}

	private static String alertKey(Opportunity opportunity) {
		if (opportunity.auctionUuid != null && !opportunity.auctionUuid.isBlank()) {
			return opportunity.auctionUuid;
		}
		if (opportunity.variantKey != null && !opportunity.variantKey.isBlank()) {
			return opportunity.variantKey;
		}
		return normalizeItemKey(opportunity.itemName) + ":" + opportunity.buyPriceCoins;
	}

	private static String buildVariantKey(JsonObject auction, String rawItemName) {
		String safeRawName = rawItemName == null ? "" : rawItemName;
		String itemLoreRaw = getStringOr(auction, "item_lore", "");
		String extraRaw = getStringOr(auction, "extra", "");
		String combinedDetail = itemLoreRaw.isBlank() ? extraRaw : itemLoreRaw + "\n" + extraRaw;

		String baseName = sanitizeBaseName(safeRawName);
		String baseKey = normalizeItemKey(baseName);
		if (baseKey.isBlank()) {
			baseKey = normalizeItemKey(safeRawName);
		}
		if (baseKey.isBlank()) {
			return "";
		}

		String tier = normalizeItemKey(getStringOr(auction, "tier", "unknown"));
		String category = normalizeItemKey(getStringOr(auction, "category", "misc"));
		int stars = countChar(safeRawName, '✪');
		int masterStars = countAnyChar(safeRawName, "➊➋➌➍➎");
		String ultimateEnchant = normalizeItemKey(extractUltimateEnchantSignature(combinedDetail));
		String abilitySignature = normalizeItemKey(extractAbilitySignature(combinedDetail));

		StringBuilder key = new StringBuilder(baseKey.length() + 48);
		key.append(baseKey)
			.append("|t=").append(tier.isBlank() ? "unknown" : tier)
			.append("|c=").append(category.isBlank() ? "misc" : category)
			.append("|s=").append(stars)
			.append("|ms=").append(masterStars);
		if (!ultimateEnchant.isBlank()) {
			key.append("|u=").append(ultimateEnchant);
		}
		if (!abilitySignature.isBlank()) {
			key.append("|ab=").append(abilitySignature);
		}
		return key.toString();
	}

	private static String sanitizeBaseName(String rawItemName) {
		String plain = stripColorCodes(rawItemName);
		if (plain.isBlank()) {
			return "";
		}
		String withoutLead = LEADING_DECOR_PATTERN.matcher(plain).replaceFirst("").trim();
		String withoutStars = STAR_SUFFIX_PATTERN.matcher(withoutLead).replaceFirst("").trim();
		String selected = withoutStars.isBlank() ? plain : withoutStars;
		return selected.replaceAll("\\s+", " ").trim();
	}

	private static String stripColorCodes(String value) {
		if (value == null || value.isBlank()) {
			return "";
		}
		String normalized = value.replace("Â", "");
		String withoutCodes = COLOR_CODE_PATTERN.matcher(normalized).replaceAll("");
		return withoutCodes.trim();
	}

	private static int countChar(String text, char needle) {
		if (text == null || text.isBlank()) {
			return 0;
		}
		int total = 0;
		for (int i = 0; i < text.length(); i++) {
			if (text.charAt(i) == needle) {
				total++;
			}
		}
		return total;
	}

	private static int countAnyChar(String text, String needles) {
		if (text == null || text.isBlank() || needles == null || needles.isBlank()) {
			return 0;
		}
		int total = 0;
		for (int i = 0; i < text.length(); i++) {
			if (needles.indexOf(text.charAt(i)) >= 0) {
				total++;
			}
		}
		return total;
	}

	private static String extractUltimateEnchantSignature(String loreRaw) {
		if (loreRaw == null || loreRaw.isBlank()) {
			return "";
		}
		String normalizedRaw = loreRaw.replace("Â", "");
		String[] lines = normalizedRaw.split("\\r?\\n");
		for (String line : lines) {
			if (line == null || !line.contains("§d§l")) {
				continue;
			}
			String plain = stripColorCodes(line);
			if (plain.isBlank()) {
				continue;
			}
			String firstSegment = plain.split(",")[0].trim();
			firstSegment = ROMAN_SUFFIX_PATTERN.matcher(firstSegment).replaceAll("").trim();
			String upper = firstSegment.toUpperCase(Locale.ROOT);
			if (upper.contains("DUNGEON") || upper.contains("RARITY")) {
				continue;
			}
			if (firstSegment.length() > 32) {
				continue;
			}
			return firstSegment;
		}
		return "";
	}

	private static String extractAbilitySignature(String loreRaw) {
		if (loreRaw == null || loreRaw.isBlank()) {
			return "";
		}
		String plainLore = stripColorCodes(loreRaw);
		if (plainLore.isBlank()) {
			return "";
		}

		Set<String> signatures = new LinkedHashSet<>();
		Matcher matcher = ABILITY_PATTERN.matcher(plainLore);
		while (matcher.find()) {
			String ability = cleanupSignatureToken(matcher.group(1));
			if (!ability.isBlank()) {
				signatures.add(ability);
			}
			if (signatures.size() >= 3) {
				break;
			}
		}

		if (signatures.isEmpty()) {
			return "";
		}
		return String.join("+", signatures);
	}

	private static String cleanupSignatureToken(String value) {
		if (value == null || value.isBlank()) {
			return "";
		}
		String cleaned = value.replaceAll("(?i)\\b(RIGHT CLICK|LEFT CLICK|SHIFT|SNEAK|HOLD)\\b.*$", "");
		cleaned = cleaned.replaceAll("[^A-Za-z0-9 +'\\-]", " ");
		return cleaned.replaceAll("\\s+", " ").trim();
	}

	private static String normalizeItemKey(String input) {
		String plain = stripColorCodes(input);
		if (plain.isBlank()) {
			return "";
		}
		return plain
			.toLowerCase(Locale.ROOT)
			.replaceAll("[^a-z0-9\\s\\-\\[\\]]", "")
			.replaceAll("\\s+", " ")
			.trim();
	}

	private static String getStringOr(JsonObject object, String key, String fallback) {
		if (!object.has(key) || object.get(key).isJsonNull()) {
			return fallback;
		}

		try {
			return object.get(key).getAsString();
		} catch (Exception ignored) {
			return fallback;
		}
	}

	private static int getIntOr(JsonObject object, String key, int fallback) {
		if (!object.has(key) || object.get(key).isJsonNull()) {
			return fallback;
		}

		try {
			return object.get(key).getAsInt();
		} catch (Exception ignored) {
			return fallback;
		}
	}

	private static long getLongOr(JsonObject object, String key, long fallback) {
		if (!object.has(key) || object.get(key).isJsonNull()) {
			return fallback;
		}

		try {
			return object.get(key).getAsLong();
		} catch (Exception ignored) {
			return fallback;
		}
	}

	private static String compactError(String message) {
		if (message == null || message.isBlank()) {
			return "unknown";
		}

		String cleaned = message.replaceAll("\\s+", " ").trim();
		return cleaned.length() > 64 ? cleaned.substring(0, 64) + "..." : cleaned;
	}

	private static String formatMillions(long coins) {
		return String.format(Locale.US, "%.1fM", coins / 1_000_000.0d);
	}

	private static final class PagePayload {
		private final int totalPages;
		private final long lastUpdated;
		private final JsonArray auctions;

		private PagePayload(int totalPages, long lastUpdated, JsonArray auctions) {
			this.totalPages = totalPages;
			this.lastUpdated = lastUpdated;
			this.auctions = auctions;
		}
	}

	private static final class AuctionRow {
		private final String auctionUuid;
		private final String itemName;
		private final String variantKey;
		private final long buyPriceCoins;
		private final long startEpochMs;

		private AuctionRow(String auctionUuid, String itemName, String variantKey, long buyPriceCoins, long startEpochMs) {
			this.auctionUuid = auctionUuid;
			this.itemName = itemName;
			this.variantKey = variantKey;
			this.buyPriceCoins = buyPriceCoins;
			this.startEpochMs = startEpochMs;
		}
	}

	private static final class MarketSnapshot {
		private final long snapshotId;
		private final int totalPages;
		private final List<AuctionRow> auctions;
		private final Map<String, Long> cheapestByVariant;
		private final boolean refreshed;

		private MarketSnapshot(
			long snapshotId,
			int totalPages,
			List<AuctionRow> auctions,
			Map<String, Long> cheapestByVariant,
			boolean refreshed
		) {
			this.snapshotId = snapshotId;
			this.totalPages = totalPages;
			this.auctions = auctions;
			this.cheapestByVariant = cheapestByVariant;
			this.refreshed = refreshed;
		}
	}

	private static final class DetectionResult {
		private final List<Opportunity> opportunities;
		private final Set<String> currentAuctionIds;
		private final Map<String, Long> currentCheapestByVariant;
		private final int newAuctionCount;
		private final boolean baselineWasReady;

		private DetectionResult(
			List<Opportunity> opportunities,
			Set<String> currentAuctionIds,
			Map<String, Long> currentCheapestByVariant,
			int newAuctionCount,
			boolean baselineWasReady
		) {
			this.opportunities = opportunities;
			this.currentAuctionIds = currentAuctionIds;
			this.currentCheapestByVariant = currentCheapestByVariant;
			this.newAuctionCount = newAuctionCount;
			this.baselineWasReady = baselineWasReady;
		}
	}

	public static final class Opportunity {
		public final String auctionUuid;
		public final String variantKey;
		public final String itemName;
		public final long buyPriceCoins;
		public final long referencePriceCoins;
		public final long estimatedProfitCoins;
		public final long detectedAtEpochMs;

		public Opportunity(
			String auctionUuid,
			String variantKey,
			String itemName,
			long buyPriceCoins,
			long referencePriceCoins,
			long estimatedProfitCoins,
			long detectedAtEpochMs
		) {
			this.auctionUuid = auctionUuid;
			this.variantKey = variantKey;
			this.itemName = itemName;
			this.buyPriceCoins = buyPriceCoins;
			this.referencePriceCoins = referencePriceCoins;
			this.estimatedProfitCoins = estimatedProfitCoins;
			this.detectedAtEpochMs = detectedAtEpochMs;
		}
	}

	@FunctionalInterface
	public interface AlertListener {
		void onOpportunities(List<Opportunity> opportunities);
	}
}
