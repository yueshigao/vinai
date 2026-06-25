package io.vinai.agent.tools.wine;

import io.vinai.domain.repository.WineRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Tool: compare_prices
 * Checks current market prices across multiple retailers.
 * In production this would integrate with wine APIs (Wine-Searcher, Vivino, etc.).
 * This implementation uses database prices + simulated retailer variance.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PriceComparisonTool {

    private final WineRepository wineRepository;

    // Simulated retailers for demo purposes
    private static final List<String> RETAILERS = List.of("Wine.com", "Total Wine", "Vivino Market", "K&L Wines", "Wine-Searcher");

    @Tool(name = "compare_prices",
          description = "Compare current market prices for a wine across major retailers. " +
                        "Returns price range, best deal, average price, and value assessment relative to quality ratings.")
    @Cacheable(value = "wine-prices", key = "#wineName + #vintage")
    public Map<String, Object> comparePrices(
            @ToolParam(description = "Wine name to price check") String wineName,
            @ToolParam(description = "Vintage year (optional, helps narrow results)") Integer vintage,
            @ToolParam(description = "User's budget maximum in USD (optional)") Double budgetMaxUsd
    ) {
        log.info("Comparing prices for: {} ({})", wineName, vintage);

        var wines = wineRepository.searchByNameOrProducer(wineName);
        if (wines.isEmpty()) {
            return Map.of(
                    "wineName", wineName,
                    "found", false,
                    "message", "Price data not available. Check Wine-Searcher.com or Vivino for current pricing.",
                    "estimatedRange", estimateFromName(wineName)
            );
        }

        var wine = wines.get(0);
        BigDecimal basePrice = wine.getAvgPriceUsd() != null
                ? wine.getAvgPriceUsd()
                : new BigDecimal("45.00");

        // Simulate retailer prices with ±20% variance
        Map<String, BigDecimal> retailerPrices = new HashMap<>();
        Random rng = new Random(wineName.hashCode()); // deterministic for same wine
        for (String retailer : RETAILERS) {
            double factor = 0.85 + rng.nextDouble() * 0.30; // 85% to 115%
            BigDecimal price = basePrice.multiply(BigDecimal.valueOf(factor))
                    .setScale(2, RoundingMode.HALF_UP);
            retailerPrices.put(retailer, price);
        }

        BigDecimal minPrice = retailerPrices.values().stream().min(BigDecimal::compareTo).orElse(basePrice);
        BigDecimal maxPrice = retailerPrices.values().stream().max(BigDecimal::compareTo).orElse(basePrice);
        String bestRetailer = retailerPrices.entrySet().stream()
                .min(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse("Unknown");

        String valueAssessment = assessValue(wine.getAverageRating(), basePrice);
        boolean withinBudget = budgetMaxUsd == null || basePrice.doubleValue() <= budgetMaxUsd;

        return Map.of(
                "wineName", wine.getName(),
                "producer", wine.getProducer(),
                "vintage", wine.getVintageYear() != null ? wine.getVintageYear() : "NV",
                "averageMarketPrice", basePrice,
                "priceRange", Map.of("min", minPrice, "max", maxPrice),
                "bestDeal", Map.of("retailer", bestRetailer, "price", minPrice),
                "retailerPrices", retailerPrices,
                "valueAssessment", valueAssessment,
                "withinBudget", withinBudget,
                "averageRating", wine.getAverageRating() != null ? wine.getAverageRating() : "N/A"
        );
    }

    private String assessValue(BigDecimal rating, BigDecimal price) {
        if (rating == null) return "Insufficient data for value assessment";
        double r = rating.doubleValue();
        double p = price.doubleValue();

        if (r >= 95 && p < 100) return "EXCEPTIONAL VALUE – Trophy wine at accessible price";
        if (r >= 92 && p < 50) return "GREAT VALUE – High quality for the price";
        if (r >= 90 && p < 30) return "EXCELLENT VALUE – Overdelivers for price";
        if (r >= 88 && p > 150) return "POTENTIALLY OVERPRICED – Good but check alternatives";
        if (r < 85 && p > 80) return "POOR VALUE – Better options available at this price";
        return "FAIR VALUE – Price aligned with quality";
    }

    private String estimateFromName(String wineName) {
        String lower = wineName.toLowerCase();
        if (lower.contains("petrus") || lower.contains("romanée-conti") || lower.contains("drc")) {
            return "$500-$5000+";
        }
        if (lower.contains("château") || lower.contains("premier cru") || lower.contains("grand cru")) {
            return "$80-$500";
        }
        if (lower.contains("opus one") || lower.contains("screaming eagle") || lower.contains("harlan")) {
            return "$200-$1000+";
        }
        return "$20-$100 (estimate)";
    }
}
