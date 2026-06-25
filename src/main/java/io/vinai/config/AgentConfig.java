package io.vinai.config;

import io.vinai.agent.tools.email.EmailRecommendationTool;
import io.vinai.agent.tools.wine.*;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Wires all wine tools into a list of ToolCallback instances
 * that Spring AI uses for function calling with Claude.
 */
@Configuration
public class AgentConfig {

    @Bean
    public List<ToolCallback> wineTools(
            WineSearchTool wineSearchTool,
            VintageQualityTool vintageQualityTool,
            FoodPairingTool foodPairingTool,
            WineRatingsTool wineRatingsTool,
            PriceComparisonTool priceComparisonTool,
            TastingNoteAnalyzerTool tastingNoteAnalyzerTool,
            EmailRecommendationTool emailRecommendationTool
    ) {
        return List.of(
                ToolCallbacks.from(wineSearchTool),
                ToolCallbacks.from(vintageQualityTool),
                ToolCallbacks.from(foodPairingTool),
                ToolCallbacks.from(wineRatingsTool),
                ToolCallbacks.from(priceComparisonTool),
                ToolCallbacks.from(tastingNoteAnalyzerTool),
                ToolCallbacks.from(emailRecommendationTool)
        );
    }
}
