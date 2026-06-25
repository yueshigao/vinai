package io.vinai.agent.tools.wine;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.vinai.domain.model.Wine;
import io.vinai.domain.repository.WineRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Tool: search_wines
 * Searches the wine database by various criteria.
 * Results are cached for 24 hours to minimize DB load.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WineSearchTool {

    private final WineRepository wineRepository;

    @Tool(name = "search_wines",
          description = "Search for wines by region, grape variety, type, price range, or minimum rating. " +
                        "Returns a list of matching wines with key attributes.")
    @Cacheable(value = "wine-search", key = "#region + #grapeVariety + #wineType + #maxPriceUsd + #minRating")
    public List<Map<String, Object>> searchWines(
            @ToolParam(description = "Wine region (e.g. 'Bordeaux', 'Napa Valley', 'Barolo')") String region,
            @ToolParam(description = "Grape variety (e.g. 'Cabernet Sauvignon', 'Pinot Noir')") String grapeVariety,
            @ToolParam(description = "Wine type: RED, WHITE, ROSE, SPARKLING, DESSERT, FORTIFIED") String wineType,
            @ToolParam(description = "Maximum price in USD") Double maxPriceUsd,
            @ToolParam(description = "Minimum rating score (0-100)") Double minRating
    ) {
        log.info("Searching wines: region={}, grape={}, type={}, maxPrice={}, minRating={}",
                region, grapeVariety, wineType, maxPriceUsd, minRating);

        List<Wine> wines;

        if (region != null && !region.isBlank()) {
            wines = wineRepository.findByRegionName(region);
        } else if (wineType != null && !wineType.isBlank()) {
            try {
                wines = wineRepository.findByWineType(Wine.WineType.valueOf(wineType.toUpperCase()));
            } catch (IllegalArgumentException e) {
                log.warn("Invalid wine type: {}", wineType);
                wines = wineRepository.findAll();
            }
        } else {
            wines = wineRepository.findAll();
        }

        // Apply price filter
        if (maxPriceUsd != null) {
            BigDecimal maxPrice = BigDecimal.valueOf(maxPriceUsd);
            wines = wines.stream()
                    .filter(w -> w.getAvgPriceUsd() == null || w.getAvgPriceUsd().compareTo(maxPrice) <= 0)
                    .collect(Collectors.toList());
        }

        // Apply rating filter
        if (minRating != null) {
            BigDecimal min = BigDecimal.valueOf(minRating);
            wines = wines.stream()
                    .filter(w -> w.getAverageRating() != null && w.getAverageRating().compareTo(min) >= 0)
                    .collect(Collectors.toList());
        }

        log.info("Found {} wines matching criteria", wines.size());
        return wines.stream().limit(20).map(this::toMap).collect(Collectors.toList());
    }

    private Map<String, Object> toMap(Wine w) {
        return Map.of(
                "id", w.getId().toString(),
                "name", w.getName(),
                "producer", w.getProducer(),
                "region", w.getRegion() != null ? w.getRegion().getName() : "Unknown",
                "wineType", w.getWineType().name(),
                "vintage", w.getVintageYear() != null ? w.getVintageYear() : "NV",
                "averageRating", w.getAverageRating() != null ? w.getAverageRating() : "N/A",
                "avgPriceUsd", w.getAvgPriceUsd() != null ? w.getAvgPriceUsd() : "N/A",
                "description", w.getDescription() != null ? w.getDescription() : ""
        );
    }
}
