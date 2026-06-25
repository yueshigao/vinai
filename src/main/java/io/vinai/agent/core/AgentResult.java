package io.vinai.agent.core;

import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
@Builder
public class AgentResult {

    private String sessionId;
    private boolean success;
    private String response;
    private List<WineRecommendation> recommendations;
    private String clarificationNeeded;
    private int totalToolCalls;
    private int reflectionCycles;
    private long executionTimeMs;
    private String errorMessage;

    @Data
    @Builder
    public static class WineRecommendation {
        private String wineName;
        private String producer;
        private String region;
        private Integer vintage;
        private Double rating;
        private Double estimatedPrice;
        private String reasoning;
        private List<String> foodPairings;
        private Map<String, Object> metadata;
    }
}
