package io.vinai.agent.core;

import lombok.Builder;
import lombok.Data;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Captures all mutable state during a single OPE (Observe-Plan-Execute) cycle.
 * Passed through the agent loop so each phase can read and write shared context.
 */
@Data
@Builder
public class AgentState {

    private String sessionId;
    private String originalQuery;
    private String userId;

    // Planning phase outputs
    private AgentPlan currentPlan;

    // Execution tracking
    @Builder.Default
    private List<ToolCallRecord> toolCallHistory = new ArrayList<>();

    @Builder.Default
    private Map<String, Object> observations = new HashMap<>();

    // Reflection state
    @Builder.Default
    private int reflectionCycles = 0;

    @Builder.Default
    private int totalToolCalls = 0;

    // Final output
    private String synthesizedResponse;
    private String pendingClarification;

    // Phase tracking
    @Builder.Default
    private Phase currentPhase = Phase.OBSERVE;

    // Signals
    @Builder.Default
    private boolean shouldStop = false;

    @Builder.Default
    private boolean needsClarification = false;

    public void recordToolCall(String toolName, Map<String, Object> input, Map<String, Object> output, boolean success, long durationMs) {
        toolCallHistory.add(ToolCallRecord.builder()
                .toolName(toolName)
                .input(input)
                .output(output)
                .success(success)
                .durationMs(durationMs)
                .build());
        totalToolCalls++;
    }

    public void addObservation(String key, Object value) {
        observations.put(key, value);
    }

    public enum Phase {
        OBSERVE, PLAN, EXECUTE, REFLECT, SYNTHESIZE, DONE
    }

    @Data
    @Builder
    public static class ToolCallRecord {
        private String toolName;
        private Map<String, Object> input;
        private Map<String, Object> output;
        private boolean success;
        private long durationMs;
        private String errorMessage;
    }
}
