package io.vinai.agent.planning;

import io.vinai.agent.core.AgentPlan;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.anthropic.AnthropicChatModel;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class WinePlanningService {

    private final AnthropicChatModel chatModel;

    private static final String PLANNING_SYSTEM = """
            You are a wine research planning agent. Your job is to decompose wine queries into
            optimal research sub-tasks and determine which tools to use in what order.

            Available tools:
            - search_wines: find wines by region, grape, type, price, rating
            - get_vintage_quality: get vintage scores for a region and year
            - find_food_pairing: get wine recommendations for a dish
            - get_wine_ratings: fetch critic ratings for a specific wine
            - compare_prices: check market prices across retailers
            - analyze_tasting_notes: summarize tasting notes for a wine
            - send_recommendation: email a personalized recommendation report

            Query types and optimal tool sequences:
            - RECOMMENDATION: search_wines → get_vintage_quality → get_wine_ratings → compare_prices
            - PAIRING: find_food_pairing → search_wines → get_wine_ratings
            - RESEARCH: search_wines → analyze_tasting_notes → get_vintage_quality
            - COMPARISON: get_wine_ratings (multiple) → compare_prices → analyze_tasting_notes
            - PRICE_CHECK: search_wines → compare_prices
            """;

    public AgentPlan createPlan(String query, String queryAnalysis, Map<String, Object> userMemory) {
        log.debug("Creating plan for query: {}", query);

        String planPrompt = """
                Create a research plan for this wine query:
                Query: %s
                Analysis: %s
                User preferences: %s

                Return a structured plan with:
                1. userIntent (what the user really wants)
                2. queryType (RECOMMENDATION/PAIRING/RESEARCH/COMPARISON/PRICE_CHECK)
                3. subTasks (list of research steps)
                4. toolSequence (ordered list of tools with purpose)
                5. successCriteria (how to know when we have enough information)
                6. requiresUserClarification (true/false)
                7. clarificationQuestion (if needed)
                """.formatted(query, queryAnalysis, userMemory);

        String planResponse = callModel(planPrompt);
        return parsePlanFromResponse(planResponse, query);
    }

    public AgentPlan revisePlan(AgentPlan existingPlan, String replanReason) {
        log.info("Revising plan: {}", replanReason);

        String revisePrompt = """
                The current wine research plan needs revision.
                Original plan: %s
                Reason for revision: %s

                Create a revised plan that addresses the gaps identified.
                Focus on what additional information is still needed.
                """.formatted(existingPlan, replanReason);

        String response = callModel(revisePrompt);
        return parsePlanFromResponse(response, existingPlan.getUserIntent());
    }

    private AgentPlan parsePlanFromResponse(String response, String fallbackIntent) {
        // In a real implementation, parse structured JSON from the LLM response
        // For robustness, we use a defensive parser with sensible defaults

        List<AgentPlan.PlannedToolCall> toolSequence = new ArrayList<>();

        if (response.contains("RECOMMENDATION") || response.contains("recommend")) {
            toolSequence.add(toolCall("search_wines", "Find relevant wines", 1, true));
            toolSequence.add(toolCall("get_vintage_quality", "Check vintage scores", 2, false));
            toolSequence.add(toolCall("get_wine_ratings", "Verify ratings from critics", 3, true));
            toolSequence.add(toolCall("compare_prices", "Check market prices", 4, false));
        } else if (response.contains("PAIRING") || response.contains("pairing") || response.contains("food")) {
            toolSequence.add(toolCall("find_food_pairing", "Find compatible wine styles", 1, true));
            toolSequence.add(toolCall("search_wines", "Find specific wines matching the style", 2, true));
            toolSequence.add(toolCall("get_wine_ratings", "Verify quality", 3, false));
        } else if (response.contains("COMPARISON") || response.contains("compare") || response.contains("vs")) {
            toolSequence.add(toolCall("get_wine_ratings", "Get ratings for all wines", 1, true));
            toolSequence.add(toolCall("compare_prices", "Compare prices", 2, true));
            toolSequence.add(toolCall("analyze_tasting_notes", "Analyze and compare tasting profiles", 3, false));
        } else {
            // Default research plan
            toolSequence.add(toolCall("search_wines", "Initial wine search", 1, true));
            toolSequence.add(toolCall("get_wine_ratings", "Get quality ratings", 2, true));
        }

        return AgentPlan.builder()
                .userIntent(fallbackIntent)
                .queryType(extractQueryType(response))
                .subTasks(extractSubTasks(response))
                .toolSequence(toolSequence)
                .successCriteria("At least 3 wines found with ratings and prices")
                .maxToolCalls(10)
                .requiresUserClarification(response.contains("clarification") || response.contains("CLARIFY"))
                .build();
    }

    private String extractQueryType(String response) {
        if (response.contains("PAIRING")) return "PAIRING";
        if (response.contains("COMPARISON")) return "COMPARISON";
        if (response.contains("PRICE_CHECK")) return "PRICE_CHECK";
        if (response.contains("RESEARCH")) return "RESEARCH";
        return "RECOMMENDATION";
    }

    private List<String> extractSubTasks(String response) {
        // Simple extraction — production would parse structured JSON
        return List.of(
                "Identify user intent and constraints",
                "Search for relevant wines",
                "Validate quality with critic scores",
                "Check pricing and value",
                "Synthesize personalized recommendations"
        );
    }

    private AgentPlan.PlannedToolCall toolCall(String name, String purpose, int order, boolean mandatory) {
        return AgentPlan.PlannedToolCall.builder()
                .toolName(name)
                .purpose(purpose)
                .order(order)
                .mandatory(mandatory)
                .build();
    }

    private String callModel(String prompt) {
        return chatModel.call(new Prompt(List.of(
                new SystemMessage(PLANNING_SYSTEM),
                new UserMessage(prompt)
        ))).getResult().getOutput().getText();
    }
}
