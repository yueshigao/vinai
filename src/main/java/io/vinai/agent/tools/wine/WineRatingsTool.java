package io.vinai.agent.tools.wine;

import io.vinai.domain.model.TastingNote;
import io.vinai.domain.model.Wine;
import io.vinai.domain.repository.TastingNoteRepository;
import io.vinai.domain.repository.WineRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.stream.Collectors;

/**
 * Tool: get_wine_ratings
 * Aggregates critic ratings from multiple sources for a specific wine.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WineRatingsTool {

    private final WineRepository wineRepository;
    private final TastingNoteRepository tastingNoteRepository;

    @Tool(name = "get_wine_ratings",
          description = "Get aggregated critic ratings for a specific wine from Parker, Suckling, Decanter, and other sources. " +
                        "Returns individual scores, consensus rating, and whether the wine is consistently well-rated.")
    @Cacheable(value = "wine-ratings", key = "#wineName + #producer + #vintage")
    public Map<String, Object> getWineRatings(
            @ToolParam(description = "Wine name (e.g. 'Château Margaux', 'Opus One')") String wineName,
            @ToolParam(description = "Producer or winery name") String producer,
            @ToolParam(description = "Vintage year (optional)") Integer vintage
    ) {
        log.info("Getting ratings for: {} by {} ({})", wineName, producer, vintage);

        // Search by name
        List<Wine> wines = wineRepository.searchByNameOrProducer(wineName);
        if (wines.isEmpty() && producer != null) {
            wines = wineRepository.searchByNameOrProducer(producer);
        }

        if (wines.isEmpty()) {
            return Map.of(
                    "wineName", wineName,
                    "found", false,
                    "message", "Wine not found in database. For accurate ratings, check Wine Spectator, Decanter, or Vivino directly.",
                    "suggestion", "Try searching with just the estate/winery name"
            );
        }

        Wine wine = wines.get(0);
        if (vintage != null && wine.getVintageYear() != null && !wine.getVintageYear().equals(vintage)) {
            wine = wines.stream()
                    .filter(w -> vintage.equals(w.getVintageYear()))
                    .findFirst()
                    .orElse(wine);
        }

        List<TastingNote> notes = tastingNoteRepository.findByWineIdOrderByScoreDesc(wine.getId());

        Map<String, Integer> scoresBySource = notes.stream()
                .filter(n -> n.getScore() != null && n.getSource() != null)
                .collect(Collectors.toMap(
                        TastingNote::getSource,
                        TastingNote::getScore,
                        (existing, replacement) -> existing
                ));

        OptionalDouble avgScore = notes.stream()
                .filter(n -> n.getScore() != null)
                .mapToInt(TastingNote::getScore)
                .average();

        boolean consistentlyHighRated = avgScore.isPresent() && avgScore.getAsDouble() >= 90
                && notes.stream().filter(n -> n.getScore() != null).allMatch(n -> n.getScore() >= 87);

        return Map.of(
                "wineName", wine.getName(),
                "producer", wine.getProducer(),
                "vintage", wine.getVintageYear() != null ? wine.getVintageYear() : "NV",
                "region", wine.getRegion() != null ? wine.getRegion().getName() : "Unknown",
                "averageRating", avgScore.isPresent() ? Math.round(avgScore.getAsDouble() * 10.0) / 10.0 : "N/A",
                "scoresBySource", scoresBySource,
                "totalReviews", notes.size(),
                "consistentlyHighRated", consistentlyHighRated,
                "topNote", notes.isEmpty() ? "" : notes.get(0).getNoteText(),
                "vivinoRating", wine.getAverageRating() != null ? wine.getAverageRating() : "N/A"
        );
    }
}
