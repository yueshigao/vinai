package io.vinai.agent.tools.wine;

import io.vinai.domain.model.VintageScore;
import io.vinai.domain.repository.VintageScoreRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Tool: get_vintage_quality
 * Returns vintage quality scores for a wine region and optional specific year.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VintageQualityTool {

    private final VintageScoreRepository vintageScoreRepository;

    @Tool(name = "get_vintage_quality",
          description = "Get vintage quality scores for a wine region. If year is provided, returns that specific " +
                        "vintage. Otherwise returns the last 10 years. Includes Parker, Suckling, and Decanter scores.")
    @Cacheable(value = "vintage-quality", key = "#region + #year")
    public Map<String, Object> getVintageQuality(
            @ToolParam(description = "Wine region (e.g. 'Bordeaux', 'Burgundy', 'Napa Valley')") String region,
            @ToolParam(description = "Specific vintage year (optional, e.g. 2018, 2020)") Integer year
    ) {
        log.info("Looking up vintage quality: region={}, year={}", region, year);

        if (year != null) {
            return vintageScoreRepository.findByRegionNameAndYear(region, year)
                    .map(this::toDetailedMap)
                    .orElseGet(() -> Map.of(
                            "region", region,
                            "year", year,
                            "message", "No vintage data available. This may be a young or unusual vintage.",
                            "recommendation", "Consult a specialist retailer for this specific vintage."
                    ));
        }

        List<VintageScore> scores = vintageScoreRepository.findByRegionNameOrderByYearDesc(region);
        if (scores.isEmpty()) {
            return Map.of(
                    "region", region,
                    "message", "No vintage data found for this region. Using general regional knowledge.",
                    "generalAdvice", getGeneralRegionalAdvice(region)
            );
        }

        List<Map<String, Object>> vintageList = scores.stream()
                .limit(10)
                .map(this::toSummaryMap)
                .collect(Collectors.toList());

        VintageScore best = scores.stream()
                .max((a, b) -> Integer.compare(
                        a.getOverallScore() != null ? a.getOverallScore() : 0,
                        b.getOverallScore() != null ? b.getOverallScore() : 0))
                .orElse(null);

        return Map.of(
                "region", region,
                "vintages", vintageList,
                "bestVintage", best != null ? best.getYear() : "Unknown",
                "bestVintageScore", best != null && best.getOverallScore() != null ? best.getOverallScore() : "N/A"
        );
    }

    private Map<String, Object> toDetailedMap(VintageScore vs) {
        return Map.of(
                "region", vs.getRegion().getName(),
                "year", vs.getYear(),
                "overallScore", vs.getOverallScore() != null ? vs.getOverallScore() : "N/A",
                "parkerScore", vs.getParkerScore() != null ? vs.getParkerScore() : "N/A",
                "sucklingScore", vs.getSucklingScore() != null ? vs.getSucklingScore() : "N/A",
                "decanterScore", vs.getDecanterScore() != null ? vs.getDecanterScore() : "N/A",
                "qualityDescription", vs.getQualityDescription() != null ? vs.getQualityDescription() : "",
                "drinkingWindow", formatDrinkingWindow(vs),
                "weatherNotes", vs.getWeatherNotes() != null ? vs.getWeatherNotes() : ""
        );
    }

    private Map<String, Object> toSummaryMap(VintageScore vs) {
        return Map.of(
                "year", vs.getYear(),
                "overallScore", vs.getOverallScore() != null ? vs.getOverallScore() : "N/A",
                "qualityDescription", vs.getQualityDescription() != null ? vs.getQualityDescription() : "",
                "drinkingWindow", formatDrinkingWindow(vs)
        );
    }

    private String formatDrinkingWindow(VintageScore vs) {
        if (vs.getDrinkingWindowStart() == null) return "Unknown";
        if (vs.getDrinkingWindowEnd() == null) return vs.getDrinkingWindowStart() + "+";
        return vs.getDrinkingWindowStart() + "-" + vs.getDrinkingWindowEnd();
    }

    private String getGeneralRegionalAdvice(String region) {
        return switch (region.toLowerCase()) {
            case "bordeaux" -> "Recent top vintages: 2020, 2019, 2016, 2015, 2010, 2009, 2005";
            case "burgundy" -> "Recent top vintages: 2019, 2017, 2015, 2012, 2010, 2005";
            case "barolo" -> "Recent top vintages: 2019, 2016, 2013, 2010, 2008, 2006, 2001";
            case "napa valley" -> "Recent top vintages: 2021, 2019, 2018, 2016, 2013";
            case "rioja" -> "Recent top vintages: 2019, 2018, 2016, 2015, 2010, 2005, 2001";
            default -> "Consult a wine specialist for vintage information about this region.";
        };
    }
}
