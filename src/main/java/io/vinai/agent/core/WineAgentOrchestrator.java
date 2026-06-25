package io.vinai.agent.core;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.vinai.agent.memory.AgentMemoryService;
import io.vinai.agent.planning.WinePlanningService;
import io.vinai.domain.model.AgentAction;
import io.vinai.domain.model.ResearchSession;
import io.vinai.domain.repository.ResearchSessionRepository;
import io.vinai.guardrail.GuardrailService;
import io.vinai.guardrail.GuardrailViolation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.anthropic.AnthropicChatModel;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Core orchestrator implementing the Observe-Plan-Execute (OPE) loop for the VinAI sommelier agent.
 *
 * <p>The agent loop:
 * <ol>
 *   <li>OBSERVE – collect context (user query, memory, preferences)</li>
 *   <li>PLAN – decompose the query into sub-tasks and select tools</li>
 *   <li>EXECUTE – call tools via Claude function calling, record all actions</li>
 *   <li>REFLECT – evaluate results quality, decide whether to replan</li>
 *   <li>SYNTHESIZE – produce a structured sommelier recommendation</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WineAgentOrchestrator {

    private final AnthropicChatModel chatModel;
    private final List<ToolCallback> wineTools;
    private final WinePlanningService planningService;
    private final AgentMemoryService memoryService;
    private final GuardrailService guardrailService;
    private final ResearchSessionRepository sessionRepository;
    private final ObjectMapper objectMapper;

    @Value("${vinai.agent.max-tool-calls-per-cycle:15}")
    private int maxToolCallsPerCycle;

    @Value("${vinai.agent.max-reflection-cycles:3}")
    private int maxReflectionCycles;

    @Value("${vinai.agent.max-execution-time-seconds:120}")
    private int maxExecutionTimeSeconds;

    private static final String SYSTEM_PROMPT = """
            You are VinAI, an expert autonomous wine sommelier agent with deep knowledge of:
            - Wine regions worldwide (Bordeaux, Burgundy, Napa Valley, Barolo, Rioja, etc.)
            - Grape varieties and their characteristics
            - Vintage quality and aging potential
            - Food and wine pairing principles
            - Wine ratings from Parker, Suckling, Decanter, and other critics
            - Wine market prices and investment potential
            - Tasting notes analysis and flavor profiles

            Your mission is to provide personalized, expert wine recommendations through systematic research.

            When researching:
            1. ALWAYS verify vintage quality before recommending specific years
            2. Cross-reference ratings from multiple critics for accuracy
            3. Consider the user's budget and taste preferences
            4. Verify food pairing compatibility when relevant
            5. Flag when wines seem overpriced relative to quality

            Decision rules:
            - If 5+ consistent reviews found with scores ≥90, confidence is HIGH
            - If price > 2x market average, flag as potentially overpriced
            - If vintage score < 85, recommend a different year unless user insists
            - Always provide 3-5 recommendations at different price points

            Be authoritative but acknowledge uncertainty when data is limited.
            Always cite your sources (Parker, Suckling, Decanter, Vivino) when scoring.
            """;

    @Transactional
    public AgentResult process(String query, String userId, String sessionToken) {
        long startTime = System.currentTimeMillis();
        ResearchSession session = initSession(query, userId, sessionToken);

        AgentState state = AgentState.builder()
                .sessionId(session.getId().toString())
                .originalQuery(query)
                .userId(userId)
                .build();

        try {
            // GUARDRAIL CHECK before doing anything
            List<GuardrailViolation> violations = guardrailService.check(query, userId);
            if (!violations.isEmpty()) {
                return buildViolationResult(violations, state, startTime, session);
            }

            // OPE LOOP
            state = observe(state);
            state = plan(state);
            state = executeLoop(state, session);
            state = reflect(state);
            String response = synthesize(state);

            session.setStatus(ResearchSession.SessionStatus.COMPLETED);
            session.setCompletedAt(Instant.now());
            sessionRepository.save(session);

            return AgentResult.builder()
                    .sessionId(state.getSessionId())
                    .success(true)
                    .response(response)
                    .totalToolCalls(state.getTotalToolCalls())
                    .reflectionCycles(state.getReflectionCycles())
                    .executionTimeMs(System.currentTimeMillis() - startTime)
                    .build();

        } catch (AgentTimeoutException e) {
            session.setStatus(ResearchSession.SessionStatus.TIMEOUT);
            session.setErrorMessage("Agent timed out after " + maxExecutionTimeSeconds + "s");
            sessionRepository.save(session);
            return AgentResult.builder()
                    .sessionId(state.getSessionId())
                    .success(false)
                    .errorMessage("Research timed out. Please try a more specific query.")
                    .executionTimeMs(System.currentTimeMillis() - startTime)
                    .build();
        } catch (Exception e) {
            log.error("Agent error for session {}: {}", session.getId(), e.getMessage(), e);
            session.setStatus(ResearchSession.SessionStatus.FAILED);
            session.setErrorMessage(e.getMessage());
            sessionRepository.save(session);
            return AgentResult.builder()
                    .sessionId(state.getSessionId())
                    .success(false)
                    .errorMessage("An error occurred during wine research. Please try again.")
                    .executionTimeMs(System.currentTimeMillis() - startTime)
                    .build();
        }
    }

    // ── OBSERVE phase ──────────────────────────────────────────────────────────

    private AgentState observe(AgentState state) {
        log.debug("OBSERVE phase for session {}", state.getSessionId());
        state.setCurrentPhase(AgentState.Phase.OBSERVE);

        // Load long-term memory for this user
        if (state.getUserId() != null) {
            Map<String, Object> userMemory = memoryService.loadLongTermMemory(state.getUserId());
            state.addObservation("userMemory", userMemory);
            log.debug("Loaded {} memory entries for user {}", userMemory.size(), state.getUserId());
        }

        // Analyze query intent
        String queryAnalysis = analyzeQueryIntent(state.getOriginalQuery(),
                (Map<String, Object>) state.getObservations().getOrDefault("userMemory", Map.of()));
        state.addObservation("queryAnalysis", queryAnalysis);

        return state;
    }

    // ── PLAN phase ─────────────────────────────────────────────────────────────

    private AgentState plan(AgentState state) {
        log.debug("PLAN phase for session {}", state.getSessionId());
        state.setCurrentPhase(AgentState.Phase.PLAN);

        AgentPlan plan = planningService.createPlan(
                state.getOriginalQuery(),
                (String) state.getObservations().get("queryAnalysis"),
                (Map<String, Object>) state.getObservations().getOrDefault("userMemory", Map.of())
        );

        state.setCurrentPlan(plan);

        if (plan.isRequiresUserClarification()) {
            state.setNeedsClarification(true);
            state.setPendingClarification(plan.getClarificationQuestion());
        }

        log.info("Plan created: {} sub-tasks, {} planned tool calls",
                plan.getSubTasks().size(), plan.getToolSequence().size());
        return state;
    }

    // ── EXECUTE phase ──────────────────────────────────────────────────────────

    private AgentState executeLoop(AgentState state, ResearchSession session) {
        log.debug("EXECUTE phase for session {}", state.getSessionId());
        state.setCurrentPhase(AgentState.Phase.EXECUTE);

        long deadline = System.currentTimeMillis() + (maxExecutionTimeSeconds * 1000L);
        List<Message> conversationHistory = buildInitialMessages(state);

        while (!state.isShouldStop() && state.getTotalToolCalls() < maxToolCallsPerCycle) {
            if (System.currentTimeMillis() > deadline) {
                throw new AgentTimeoutException("Exceeded " + maxExecutionTimeSeconds + "s");
            }

            long callStart = System.currentTimeMillis();
            ChatResponse response = callModelWithTools(conversationHistory);
            long callDuration = System.currentTimeMillis() - callStart;

            AssistantMessage assistantMessage = response.getResult().getOutput();
            conversationHistory.add(assistantMessage);

            if (assistantMessage.hasToolCalls()) {
                // Process all tool calls the model requested in this turn
                List<Message> toolResults = processToolCalls(assistantMessage, state, session, callDuration);
                conversationHistory.addAll(toolResults);
                session.setToolCallsCount(state.getTotalToolCalls());
                sessionRepository.save(session);
            } else {
                // Model stopped calling tools — capture final text
                state.setSynthesizedResponse(assistantMessage.getText());
                state.setShouldStop(true);
            }
        }

        // Persist conversation summary into short-term memory
        memoryService.saveShortTermMemory(state.getSessionId(), "conversationSummary",
                Map.of("toolCalls", state.getTotalToolCalls(), "observations", state.getObservations()));

        return state;
    }

    // ── REFLECT phase ──────────────────────────────────────────────────────────

    private AgentState reflect(AgentState state) {
        if (state.getReflectionCycles() >= maxReflectionCycles) {
            return state;
        }

        log.debug("REFLECT phase (cycle {})", state.getReflectionCycles() + 1);
        state.setCurrentPhase(AgentState.Phase.REFLECT);

        String reflectionPrompt = buildReflectionPrompt(state);
        String reflection = callModelForText(reflectionPrompt);

        if (reflection.contains("REPLAN:")) {
            log.info("Agent decided to replan based on reflection");
            state = replan(state, reflection);
        } else if (reflection.contains("CLARIFY:")) {
            String question = reflection.substring(reflection.indexOf("CLARIFY:") + 8).trim();
            state.setNeedsClarification(true);
            state.setPendingClarification(question);
        }

        state.setReflectionCycles(state.getReflectionCycles() + 1);
        return state;
    }

    // ── SYNTHESIZE phase ────────────────────────────────────────────────────────

    private String synthesize(AgentState state) {
        log.debug("SYNTHESIZE phase for session {}", state.getSessionId());
        state.setCurrentPhase(AgentState.Phase.SYNTHESIZE);

        if (state.getSynthesizedResponse() != null && !state.getSynthesizedResponse().isBlank()) {
            return state.getSynthesizedResponse();
        }

        // Fallback synthesis if the loop ended without a final text response
        String synthesisPrompt = """
                Based on all the wine research you have conducted, please provide:
                1. A clear summary of findings
                2. Top 3-5 wine recommendations with reasoning
                3. Food pairing suggestions if relevant
                4. Value assessment (best value vs. premium pick)
                5. Any caveats or things the user should know

                Be specific about vintages, producers, and expected prices.
                """;
        return callModelForText(synthesisPrompt);
    }

    // ── Helpers ────────────────────────────────────────────────────────────────

    private List<Message> buildInitialMessages(AgentState state) {
        List<Message> messages = new ArrayList<>();
        messages.add(new SystemMessage(SYSTEM_PROMPT));

        Map<String, Object> userMemory = (Map<String, Object>) state.getObservations().getOrDefault("userMemory", Map.of());
        String contextualQuery = state.getOriginalQuery();
        if (!userMemory.isEmpty()) {
            contextualQuery += "\n\n[User context: " + userMemory + "]";
        }

        messages.add(new UserMessage(contextualQuery));
        return messages;
    }

    private ChatResponse callModelWithTools(List<Message> messages) {
        var options = ToolCallingChatOptions.builder()
                .toolCallbacks(wineTools)
                .build();
        return chatModel.call(new Prompt(messages, options));
    }

    private String callModelForText(String userPrompt) {
        ChatResponse response = chatModel.call(new Prompt(List.of(
                new SystemMessage(SYSTEM_PROMPT),
                new UserMessage(userPrompt)
        )));
        return response.getResult().getOutput().getText();
    }

    private List<Message> processToolCalls(AssistantMessage assistantMessage, AgentState state,
                                           ResearchSession session, long callDuration) {
        // Spring AI handles actual tool dispatch via the registered ToolCallbacks
        // We record the calls here for audit/memory purposes
        List<Message> results = new ArrayList<>();
        assistantMessage.getToolCalls().forEach(tc -> {
            log.info("Tool called: {} with args: {}", tc.name(), tc.arguments());
            // Tool results are automatically appended by Spring AI's tool calling mechanism
        });
        return results;
    }

    private String analyzeQueryIntent(String query, Map<String, Object> userMemory) {
        String prompt = """
                Analyze this wine query and extract structured intent:
                Query: "%s"
                User memory: %s

                Return JSON with: queryType (RECOMMENDATION|RESEARCH|COMPARISON|PAIRING|PRICE_CHECK|INVESTMENT),
                keyEntities (wines/regions/grapes mentioned), constraints (budget, occasion, preferences),
                ambiguities (what's unclear).
                """.formatted(query, userMemory);
        return callModelForText(prompt);
    }

    private String buildReflectionPrompt(AgentState state) {
        return """
                Review the wine research conducted so far:
                Original query: %s
                Tool calls made: %d
                Observations collected: %s

                Evaluate:
                1. Is the information sufficient to give confident recommendations?
                2. Are there contradictions in the data that need resolution?
                3. Is any critical information missing?

                Respond with one of:
                - SUFFICIENT: [brief explanation]
                - REPLAN: [what to research next and why]
                - CLARIFY: [specific question to ask the user]
                """.formatted(state.getOriginalQuery(), state.getTotalToolCalls(), state.getObservations());
    }

    private AgentState replan(AgentState state, String reflection) {
        String replanInstruction = reflection.substring(reflection.indexOf("REPLAN:") + 7).trim();
        AgentPlan revisedPlan = planningService.revisePlan(state.getCurrentPlan(), replanInstruction);
        state.setCurrentPlan(revisedPlan);
        state.setShouldStop(false);
        return state;
    }

    private ResearchSession initSession(String query, String userId, String sessionToken) {
        ResearchSession session = new ResearchSession();
        session.setQuery(query);
        session.setSessionToken(sessionToken != null ? sessionToken : UUID.randomUUID().toString());
        session.setStatus(ResearchSession.SessionStatus.PLANNING);
        return sessionRepository.save(session);
    }

    private AgentResult buildViolationResult(List<GuardrailViolation> violations, AgentState state,
                                              long startTime, ResearchSession session) {
        String message = violations.stream()
                .map(GuardrailViolation::getMessage)
                .reduce("", (a, b) -> a + "\n" + b).trim();
        session.setStatus(ResearchSession.SessionStatus.FAILED);
        session.setErrorMessage("Guardrail: " + message);
        sessionRepository.save(session);
        return AgentResult.builder()
                .sessionId(state.getSessionId())
                .success(false)
                .errorMessage(message)
                .executionTimeMs(System.currentTimeMillis() - startTime)
                .build();
    }

    public static class AgentTimeoutException extends RuntimeException {
        public AgentTimeoutException(String msg) { super(msg); }
    }
}
