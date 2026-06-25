package io.vinai.agent.core;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class AgentPlan {

    private String userIntent;
    private String queryType;
    private List<String> subTasks;
    private List<PlannedToolCall> toolSequence;
    private String successCriteria;
    private Integer maxToolCalls;
    private boolean requiresUserClarification;
    private String clarificationQuestion;

    @Data
    @Builder
    public static class PlannedToolCall {
        private String toolName;
        private String purpose;
        private int order;
        private boolean mandatory;
        private String dependsOn;
    }
}
