package io.vinai.agent.tools.wine;

import io.vinai.domain.model.Wine;
import io.vinai.domain.repository.WineRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.anthropic.AnthropicChatModel;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Tool: find_food_pairing
 * Identifies optimal wine styles and specific wines for a given dish or cuisine.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FoodPairingTool {

    private final JdbcTemplate jdbcTemplate;
    private final WineRepository wineRepository;
    private final AnthropicChatModel chatModel;

    @Tool(name = "find_food_pairing",
          description = "Find the best wine styles and specific wine recommendations for a dish or cuisine. " +
                        "Returns pairing strength, wine characteristics that complement the food, and specific suggestions.")
    @Cacheable(value = "food-pairing", key = "#dish + #cuisineType")
    public Map<String, Object> findFoodPairing(
            @ToolParam(description = "Dish name (e.g. 'Ribeye Steak', 'Salmon', 'Truffle Pasta')") String dish,
            @ToolParam(description = "Cuisine type (optional, e.g. 'Italian', 'French', 'Japanese')") String cuisineType,
            @ToolParam(description = "User's preferred wine color: RED, WHITE, ROSE, or null for any") String preferredColor
    ) {
        log.info("Finding food pairing for: dish={}, cuisine={}", dish, cuisineType);

        // Query database for known pairings
        List<Map<String, Object>> dbPairings = queryDatabasePairings(dish, cuisineType);

        // If we have good data, use it; otherwise fall back to LLM knowledge
        if (!dbPairings.isEmpty()) {
            Map<String, Object> result = new HashMap<>();
            result.put("dish", dish);
            result.put("pairings", dbPairings);
            result.put("source", "VinAI Pairing Database");

            // Find actual wines matching the pairing
            String grapeVariety = (String) dbPairings.get(0).getOrDefault("grapeVarieties", "");
            List<Map<String, Object>> matchingWines = findMatchingWines(grapeVariety, preferredColor);
            result.put("recommendedWines", matchingWines);

            return result;
        }

        // LLM fallback for unknown dishes
        return getLlmPairingAdvice(dish, cuisineType, preferredColor);
    }

    private List<Map<String, Object>> queryDatabasePairings(String dish, String cuisineType) {
        String sql = """
                SELECT dish_name, cuisine_type, wine_type, grape_varieties, pairing_strength, pairing_notes
                FROM food_pairings
                WHERE LOWER(dish_name) LIKE LOWER(?)
                   OR LOWER(?) LIKE '%' || LOWER(dish_name) || '%'
                ORDER BY pairing_strength DESC
                LIMIT 5
                """;

        try {
            return jdbcTemplate.queryForList(sql, "%" + dish + "%", dish);
        } catch (Exception e) {
            log.warn("DB pairing lookup failed: {}", e.getMessage());
            return List.of();
        }
    }

    private List<Map<String, Object>> findMatchingWines(String grapeHint, String preferredColor) {
        List<Wine> wines;
        if (grapeHint != null && !grapeHint.isBlank()) {
            wines = wineRepository.searchByNameOrProducer(grapeHint);
        } else {
            wines = wineRepository.findAll();
        }

        return wines.stream()
                .limit(5)
                .map(w -> Map.of(
                        "name", (Object) w.getName(),
                        "producer", w.getProducer(),
                        "type", w.getWineType().name(),
                        "avgPrice", w.getAvgPriceUsd() != null ? w.getAvgPriceUsd() : "N/A"
                ))
                .collect(Collectors.toList());
    }

    private Map<String, Object> getLlmPairingAdvice(String dish, String cuisineType, String preferredColor) {
        String prompt = """
                As a wine sommelier, provide food pairing advice for: %s (%s cuisine).
                %s

                Return:
                1. Best wine styles to pair (with WHY)
                2. Specific grape varieties to look for
                3. Regions known for ideal pairings
                4. Wine characteristics to seek (body, tannin, acidity)
                5. What to avoid
                """.formatted(dish, cuisineType != null ? cuisineType : "any",
                preferredColor != null ? "User prefers " + preferredColor + " wine." : "");

        String advice = chatModel.call(new Prompt(new UserMessage(prompt)))
                .getResult().getOutput().getText();

        return Map.of(
                "dish", dish,
                "advice", advice,
                "source", "VinAI Sommelier Knowledge",
                "note", "These are general pairing principles. Individual wine quality matters too."
        );
    }
}
