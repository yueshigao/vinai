package io.vinai.controller;

import io.vinai.agent.core.AgentResult;
import io.vinai.agent.core.WineAgentOrchestrator;
import io.vinai.domain.model.ResearchSession;
import io.vinai.domain.repository.ResearchSessionRepository;
import io.vinai.mcp.VinAIMcpServer;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class WineAgentController {

    private final WineAgentOrchestrator agentOrchestrator;
    private final ResearchSessionRepository sessionRepository;
    private final VinAIMcpServer mcpServer;

    /**
     * Main endpoint: submit a wine research query to VinAI.
     */
    @PostMapping("/research")
    public ResponseEntity<AgentResult> research(@Valid @RequestBody ResearchRequest request) {
        log.info("Wine research request from user {}: {}", request.getUserId(), request.getQuery());
        AgentResult result = agentOrchestrator.process(
                request.getQuery(),
                request.getUserId(),
                UUID.randomUUID().toString()
        );
        return result.isSuccess()
                ? ResponseEntity.ok(result)
                : ResponseEntity.badRequest().body(result);
    }

    /**
     * Get the status and result of a past research session.
     */
    @GetMapping("/sessions/{sessionId}")
    public ResponseEntity<ResearchSession> getSession(@PathVariable UUID sessionId) {
        return sessionRepository.findById(sessionId)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * MCP capabilities endpoint — allows external agents to discover VinAI tools.
     */
    @GetMapping("/mcp/capabilities")
    public ResponseEntity<Map<String, Object>> getMcpCapabilities() {
        return ResponseEntity.ok(mcpServer.getCapabilities());
    }

    /**
     * MCP resource endpoint: wine://region/{name}
     */
    @GetMapping("/mcp/resources/region/{name}")
    public ResponseEntity<Map<String, Object>> getRegionResource(@PathVariable String name) {
        return ResponseEntity.ok(mcpServer.getRegionResource(name));
    }

    /**
     * MCP resource endpoint: wine://vintage/{region}/{year}
     */
    @GetMapping("/mcp/resources/vintage/{region}/{year}")
    public ResponseEntity<Map<String, Object>> getVintageResource(
            @PathVariable String region,
            @PathVariable Integer year) {
        return ResponseEntity.ok(mcpServer.getVintageResource(region, year));
    }

    /**
     * MCP resource endpoint: wine://pairing/{dish}
     */
    @GetMapping("/mcp/resources/pairing/{dish}")
    public ResponseEntity<Map<String, Object>> getPairingResource(@PathVariable String dish) {
        return ResponseEntity.ok(mcpServer.getPairingResource(dish));
    }

    /**
     * Health check with version info.
     */
    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        return ResponseEntity.ok(Map.of(
                "status", "UP",
                "service", "VinAI Wine Intelligence Agent",
                "version", "1.0.0"
        ));
    }

    @Data
    public static class ResearchRequest {
        @NotBlank(message = "Query cannot be blank")
        @Size(max = 2000, message = "Query must be 2000 characters or less")
        private String query;

        private String userId;

        @Email(message = "Invalid email format")
        private String userEmail;

        private Double budgetMaxUsd;
    }
}
