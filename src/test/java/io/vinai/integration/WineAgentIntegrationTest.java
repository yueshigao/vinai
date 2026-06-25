package io.vinai.integration;

import io.vinai.VinAIApplication;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Integration tests using Testcontainers.
 * Requires Docker and a valid ANTHROPIC_API_KEY environment variable.
 * Annotated with @Tag("integration") so they can be skipped in unit test runs.
 */
@Tag("integration")
@SpringBootTest(classes = VinAIApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers
class WineAgentIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine")
            .withDatabaseName("vinai_test")
            .withUsername("vinai")
            .withPassword("vinai");

    @Container
    @SuppressWarnings("resource")
    static GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine")
            .withExposedPorts(6379);

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
    }

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("Health endpoint returns UP")
    void healthEndpointReturnsUp() throws Exception {
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.service").value("VinAI Wine Intelligence Agent"));
    }

    @Test
    @DisplayName("MCP capabilities endpoint returns tool list")
    void mcpCapabilitiesReturnsToolList() throws Exception {
        mockMvc.perform(get("/api/v1/mcp/capabilities"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("VinAI Wine Intelligence"))
                .andExpect(jsonPath("$.tools").isArray())
                .andExpect(jsonPath("$.tools[0].name").value("search_wines"));
    }

    @Test
    @DisplayName("Rejects empty query with 400")
    void rejectsEmptyQuery() throws Exception {
        mockMvc.perform(post("/api/v1/research")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("MCP region resource returns Bordeaux data")
    void mcpRegionResourceReturnsBordeauxData() throws Exception {
        mockMvc.perform(get("/api/v1/mcp/resources/region/Bordeaux"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Bordeaux"))
                .andExpect(jsonPath("$.country").value("France"));
    }

    @Test
    @DisplayName("MCP pairing resource returns steak pairing advice")
    void mcpPairingResourceReturnsSteakAdvice() throws Exception {
        mockMvc.perform(get("/api/v1/mcp/resources/pairing/Ribeye Steak"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dish").value("Ribeye Steak"));
    }
}
