package io.vinai.mcp;

import io.vinai.agent.tools.wine.*;
import io.vinai.domain.model.Region;
import io.vinai.domain.model.VintageScore;
import io.vinai.domain.repository.RegionRepository;
import io.vinai.domain.repository.VintageScoreRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * MCP (Model Context Protocol) server exposing VinAI's wine tools and resources.
 *
 * <p>Tools exposed via MCP:
 * - search_wines, get_vintage_quality, find_food_pairing, get_wine_ratings, compare_prices, analyze_tasting_notes
 *
 * <p>Resources:
 * - wine://profile/{wine_id}
 * - wine://region/{region_name}
 * - wine://vintage/{region}/{year}
 * - wine://pairing/{dish}
 *
 * The MCP server enables external agents and tools to discover and call VinAI capabilities
 * through the standard MCP protocol (stdio or SSE transport).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VinAIMcpServer {

    private final WineSearchTool wineSearchTool;
    private final VintageQualityTool vintageQualityTool;
    private final FoodPairingTool foodPairingTool;
    private final WineRatingsTool wineRatingsTool;
    private final PriceComparisonTool priceComparisonTool;
    private final TastingNoteAnalyzerTool tastingNoteAnalyzerTool;
    private final RegionRepository regionRepository;
    private final VintageScoreRepository vintageScoreRepository;

    // ── MCP Resource handlers ──────────────────────────────────────────────────

    /**
     * Resource: wine://region/{region_name}
     * Returns comprehensive data about a wine region.
     */
    public Map<String, Object> getRegionResource(String regionName) {
        log.debug("MCP resource request: wine://region/{}", regionName);
        return regionRepository.findByNameIgnoreCase(regionName)
                .map(this::regionToMap)
                .orElseGet(() -> Map.of(
                        "error", "Region not found: " + regionName,
                        "knownRegions", regionRepository.findAll().stream()
                                .map(Region::getName)
                                .collect(Collectors.toList())
                ));
    }

    /**
     * Resource: wine://vintage/{region}/{year}
     * Returns vintage quality data for a region and year.
     */
    public Map<String, Object> getVintageResource(String region, Integer year) {
        log.debug("MCP resource request: wine://vintage/{}/{}", region, year);
        return vintageScoreRepository.findByRegionNameAndYear(region, year)
                .map(this::vintageToMap)
                .orElseGet(() -> Map.of(
                        "region", region,
                        "year", year,
                        "status", "Data not available",
                        "hint", "Use get_vintage_quality tool for general vintage information"
                ));
    }

    /**
     * Resource: wine://pairing/{dish}
     * Returns food pairing data for a dish.
     */
    public Map<String, Object> getPairingResource(String dish) {
        log.debug("MCP resource request: wine://pairing/{}", dish);
        return foodPairingTool.findFoodPairing(dish, null, null);
    }

    // ── Capability discovery ────────────────────────────────────────────────────

    public Map<String, Object> getCapabilities() {
        return Map.of(
                "name", "VinAI Wine Intelligence",
                "version", "1.0.0",
                "description", "Autonomous AI sommelier with deep wine domain expertise",
                "tools", List.of(
                        Map.of("name", "search_wines", "description", "Search wines by region, grape, type, price, rating"),
                        Map.of("name", "get_vintage_quality", "description", "Get vintage scores for regions and years"),
                        Map.of("name", "find_food_pairing", "description", "Find optimal wine pairings for dishes"),
                        Map.of("name", "get_wine_ratings", "description", "Aggregate critic ratings for wines"),
                        Map.of("name", "compare_prices", "description", "Compare wine prices across retailers"),
                        Map.of("name", "analyze_tasting_notes", "description", "Synthesize critic tasting notes"),
                        Map.of("name", "send_recommendation", "description", "Email personalized wine recommendations")
                ),
                "resources", List.of(
                        Map.of("uri", "wine://region/{name}", "description", "Comprehensive wine region data"),
                        Map.of("uri", "wine://vintage/{region}/{year}", "description", "Vintage quality scores"),
                        Map.of("uri", "wine://pairing/{dish}", "description", "Food pairing database"),
                        Map.of("uri", "wine://profile/{wine_id}", "description", "Detailed wine profile")
                )
        );
    }

    private Map<String, Object> regionToMap(Region r) {
        return Map.of(
                "name", r.getName(),
                "country", r.getCountry(),
                "subRegion", r.getSubRegion() != null ? r.getSubRegion() : "",
                "climateType", r.getClimateType() != null ? r.getClimateType() : "",
                "primaryGrapes", r.getPrimaryGrapes() != null ? r.getPrimaryGrapes() : List.of(),
                "description", r.getDescription() != null ? r.getDescription() : ""
        );
    }

    private Map<String, Object> vintageToMap(VintageScore vs) {
        return Map.of(
                "region", vs.getRegion().getName(),
                "year", vs.getYear(),
                "overallScore", vs.getOverallScore() != null ? vs.getOverallScore() : "N/A",
                "qualityDescription", vs.getQualityDescription() != null ? vs.getQualityDescription() : "",
                "drinkingWindow", formatWindow(vs)
        );
    }

    private String formatWindow(VintageScore vs) {
        if (vs.getDrinkingWindowStart() == null) return "Unknown";
        if (vs.getDrinkingWindowEnd() == null) return vs.getDrinkingWindowStart() + "+";
        return vs.getDrinkingWindowStart() + "-" + vs.getDrinkingWindowEnd();
    }
}
