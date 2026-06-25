package io.vinai.agent;

import io.vinai.agent.core.AgentResult;
import io.vinai.agent.core.AgentState;
import io.vinai.agent.core.WineAgentOrchestrator;
import io.vinai.agent.memory.AgentMemoryService;
import io.vinai.agent.planning.WinePlanningService;
import io.vinai.domain.model.ResearchSession;
import io.vinai.domain.repository.ResearchSessionRepository;
import io.vinai.guardrail.GuardrailService;
import io.vinai.guardrail.GuardrailViolation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.anthropic.AnthropicChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.tool.ToolCallback;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WineAgentOrchestratorTest {

    @Mock private AnthropicChatModel chatModel;
    @Mock private WinePlanningService planningService;
    @Mock private AgentMemoryService memoryService;
    @Mock private GuardrailService guardrailService;
    @Mock private ResearchSessionRepository sessionRepository;
    @Mock private com.fasterxml.jackson.databind.ObjectMapper objectMapper;

    private WineAgentOrchestrator orchestrator;

    @BeforeEach
    void setUp() {
        orchestrator = new WineAgentOrchestrator(
                chatModel,
                List.of(),
                planningService,
                memoryService,
                guardrailService,
                sessionRepository,
                objectMapper
        );
    }

    @Test
    @DisplayName("Returns failure result when guardrail blocks the query")
    void shouldBlockQueryWhenGuardrailTriggered() {
        // Given
        var session = mockSession();
        when(sessionRepository.save(any())).thenReturn(session);
        when(guardrailService.check(any(), any())).thenReturn(List.of(
                GuardrailViolation.builder()
                        .type("CONTENT_MODERATION")
                        .message("Request blocked by content policy.")
                        .severity(GuardrailViolation.Severity.BLOCK)
                        .build()
        ));

        // When
        AgentResult result = orchestrator.process("how to get drunk fast", null, null);

        // Then
        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getErrorMessage()).contains("blocked");
        verify(chatModel, never()).call(any());
    }

    @Test
    @DisplayName("Processes valid wine query and returns successful result")
    void shouldProcessValidWineQuery() {
        // Given
        var session = mockSession();
        when(sessionRepository.save(any())).thenReturn(session);
        when(guardrailService.check(any(), any())).thenReturn(List.of());
        when(memoryService.loadLongTermMemory(any())).thenReturn(Map.of());

        var plan = io.vinai.agent.core.AgentPlan.builder()
                .userIntent("Find a Bordeaux wine for steak dinner")
                .queryType("RECOMMENDATION")
                .subTasks(List.of("Search Bordeaux wines", "Check vintage", "Get ratings"))
                .toolSequence(List.of())
                .successCriteria("3+ wines with ratings")
                .maxToolCalls(10)
                .requiresUserClarification(false)
                .build();
        when(planningService.createPlan(any(), any(), any())).thenReturn(plan);

        // Simulate LLM responding with final text (no tool calls) after planning
        var analysisResponse = mockTextResponse("Analysis: RECOMMENDATION for Bordeaux red wine");
        var finalResponse = mockTextResponse("I recommend Château Palmer 2018 (Margaux), a stunning Bordeaux...");
        when(chatModel.call(any())).thenReturn(analysisResponse, finalResponse);

        // When
        AgentResult result = orchestrator.process(
                "Recommend a great Bordeaux red wine under $200 for a steak dinner",
                null,
                UUID.randomUUID().toString()
        );

        // Then
        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getResponse()).isNotBlank();
        verify(guardrailService).check(any(), any());
    }

    @Test
    @DisplayName("Handles rate limiting correctly")
    void shouldHandleRateLimiting() {
        // Given
        var session = mockSession();
        when(sessionRepository.save(any())).thenReturn(session);
        when(guardrailService.check(any(), any())).thenReturn(List.of(
                GuardrailViolation.builder()
                        .type("RATE_LIMIT")
                        .message("Too many requests. Please wait.")
                        .severity(GuardrailViolation.Severity.BLOCK)
                        .build()
        ));

        // When
        AgentResult result = orchestrator.process("What wine pairs with salmon?", "user-123", null);

        // Then
        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getErrorMessage()).contains("Too many requests");
    }

    private ResearchSession mockSession() {
        var session = new ResearchSession();
        session.setId(UUID.randomUUID());
        session.setSessionToken(UUID.randomUUID().toString());
        session.setQuery("test query");
        return session;
    }

    private ChatResponse mockTextResponse(String text) {
        var message = new AssistantMessage(text);
        var generation = new Generation(message);
        var response = mock(ChatResponse.class);
        when(response.getResult()).thenReturn(generation);
        return response;
    }
}
