# 🍷 VinAI — Wine Intelligence Agent

An autonomous AI sommelier built with **Java 17**, **Spring Boot 3**, and **Claude** (Anthropic) via **Spring AI**. VinAI demonstrates a production-grade agentic system implementing an **Observe-Plan-Execute (OPE)** loop with tool use, memory, MCP server, and safety guardrails — all through the lens of expert wine advisory.

---

## Architecture

```
┌─────────────────────────────────────────────────────────────────┐
│                        REST API Layer                           │
│         POST /api/v1/research  ·  GET /api/v1/mcp/*            │
└────────────────────────────┬────────────────────────────────────┘
                             │
┌────────────────────────────▼────────────────────────────────────┐
│               GuardrailService (pre-flight checks)              │
│   Age verification · Content moderation · Rate limiting         │
│   Prompt injection detection · Query sanitization               │
└────────────────────────────┬────────────────────────────────────┘
                             │
┌────────────────────────────▼────────────────────────────────────┐
│            WineAgentOrchestrator (OPE Loop)                     │
│                                                                 │
│  OBSERVE ──► PLAN ──► EXECUTE ──► REFLECT ──► SYNTHESIZE       │
│    │           │          │           │             │           │
│    │     WinePlanning  Tool calls  Self-eval  Final answer      │
│    │     Service       (Claude)    + replan                     │
│    │                                                            │
│    └──► AgentMemoryService (short-term Redis + long-term PG)   │
└────────────────────────────┬────────────────────────────────────┘
                             │
┌────────────────────────────▼────────────────────────────────────┐
│                     Wine Tool Suite                             │
│  search_wines  ·  get_vintage_quality  ·  find_food_pairing    │
│  get_wine_ratings  ·  compare_prices  ·  analyze_tasting_notes │
│  send_recommendation                                            │
└────────────────────────────┬────────────────────────────────────┘
                             │
┌────────────────────────────▼────────────────────────────────────┐
│              Infrastructure                                     │
│   PostgreSQL (wines, vintages, memory, sessions, audit log)     │
│   Redis (short-term memory, caching, rate limiting)             │
└─────────────────────────────────────────────────────────────────┘
```

### The OPE Loop in Detail

| Phase | What happens |
|-------|-------------|
| **Observe** | Load user's long-term memory, analyze query intent (via Claude), extract entities and constraints |
| **Plan** | Decompose query into sub-tasks, sequence tool calls optimally for the query type (RECOMMENDATION / PAIRING / COMPARISON / RESEARCH) |
| **Execute** | Call Claude with all tools registered; Claude autonomously decides which tools to call and in what order; all calls are audited |
| **Reflect** | Evaluate whether findings are sufficient; decide to REPLAN (fill gaps), CLARIFY (ask user), or SYNTHESIZE |
| **Synthesize** | Produce a structured sommelier recommendation with reasoning, food pairings, and value assessment |

---

## Features

### Autonomous Agent Capabilities
- **Self-reflection**: After collecting data, the agent evaluates quality and replans if insufficient (up to 3 cycles)
- **Task decomposition**: Complex queries like "invest in Italian wine" are broken into vintage comparison → price analysis → aging potential research
- **Decision rules**: If price > 2× market average → flag overpriced. If vintage score < 85 → recommend different year. If 5+ consistent 90+ reviews → high confidence
- **Memory**: Short-term context per session (Redis), long-term preferences per user (PostgreSQL)

### Wine Tools (Claude Function Calling)
| Tool | Description |
|------|-------------|
| `search_wines` | Filter by region, grape, type, price, rating |
| `get_vintage_quality` | Parker/Suckling/Decanter scores by region & year |
| `find_food_pairing` | Dish → compatible wine styles + specific suggestions |
| `get_wine_ratings` | Aggregate critic scores with consistency analysis |
| `compare_prices` | Market price comparison across retailers with value assessment |
| `analyze_tasting_notes` | LLM-synthesized flavor profile from multiple critics |
| `send_recommendation` | Personalized HTML email delivery |

### MCP (Model Context Protocol) Server
VinAI exposes its knowledge as an MCP server, allowing **external agents** to discover and call its capabilities:

```
# Tool discovery
GET /api/v1/mcp/capabilities

# Resources
GET /api/v1/mcp/resources/region/{name}          → wine://region/Bordeaux
GET /api/v1/mcp/resources/vintage/{region}/{year} → wine://vintage/Bordeaux/2018
GET /api/v1/mcp/resources/pairing/{dish}          → wine://pairing/Ribeye%20Steak
```

### Safety Guardrails
- **Age verification**: Blocks unverified users (21+ required)
- **Content moderation**: Blocks queries promoting harmful drinking
- **Rate limiting**: 10 req/min per user (Redis-backed)
- **Prompt injection detection**: Blocks attempts to override system instructions
- **Query sanitization**: Length limits, blank query rejection
- **Budget awareness**: Filters recommendations to user's stated maximum

---

## Quick Start

### Prerequisites
- Docker & Docker Compose
- An [Anthropic API key](https://console.anthropic.com/)
- Java 17+ (for local development)

### Run with Docker Compose

```bash
git clone https://github.com/yourusername/vinai.git
cd vinai

export ANTHROPIC_API_KEY=sk-ant-...

docker compose up -d
```

VinAI will be available at `http://localhost:8080`.

### Run Locally

```bash
# Start infrastructure
docker compose up postgres redis -d

# Run the app
ANTHROPIC_API_KEY=sk-ant-... ./mvnw spring-boot:run
```

---

## API Examples

### Wine Research Query
```bash
curl -X POST http://localhost:8080/api/v1/research \
  -H "Content-Type: application/json" \
  -d '{
    "query": "Recommend a Burgundy Pinot Noir under $80 for a mushroom risotto dinner",
    "budgetMaxUsd": 80
  }'
```

### Food Pairing Lookup
```bash
curl http://localhost:8080/api/v1/mcp/resources/pairing/Truffle%20Pasta
```

### Vintage Quality Check
```bash
curl http://localhost:8080/api/v1/mcp/resources/vintage/Barolo/2016
```

### Session History
```bash
curl http://localhost:8080/api/v1/sessions/{sessionId}
```

### Full Demo Script
```bash
./scripts/demo.sh http://localhost:8080
```

---

## Example Agent Decision Flow

**Query**: *"I'm having a dinner party with lamb chops. My budget is $120/bottle and I prefer something with aging potential."*

```
1. OBSERVE
   └── Query intent: PAIRING + RECOMMENDATION, budget $120, occasion=dinner party, aging potential desired

2. PLAN
   └── Tasks: find_food_pairing(lamb) → search_wines(RED, <$120) → get_vintage_quality → get_wine_ratings → compare_prices

3. EXECUTE (Claude calls tools autonomously)
   ├── find_food_pairing("lamb chops") → Cabernet Sauvignon, Syrah, Tempranillo recommended
   ├── search_wines(region=Rioja, type=RED, maxPrice=120) → 8 results
   ├── search_wines(region=Napa Valley, type=RED, maxPrice=120) → 6 results
   ├── get_vintage_quality(Rioja, 2016) → Score 96, "Exceptional, will age 20+ years"
   ├── get_vintage_quality(Rioja, 2015) → Score 98, "One of greatest Rioja vintages ever"
   ├── get_wine_ratings("Muga Prado Enea") → Parker 95, Suckling 96, Decanter 94
   └── compare_prices("Muga Prado Enea", 2016) → Avg $85, GREAT VALUE

4. REFLECT
   └── "Found 3 wines with 90+ ratings from 2 critics within budget. Confidence: HIGH. Proceed to synthesize."

5. SYNTHESIZE
   └── Top picks with reasoning, aging windows, food pairing notes, best retailer prices
```

---

## Tech Stack

| Layer | Technology |
|-------|-----------|
| Language | Java 17 |
| Framework | Spring Boot 3.3 |
| AI / LLM | Spring AI + Anthropic Claude |
| Agent Protocol | MCP (Model Context Protocol) |
| Database | PostgreSQL 15 + Flyway migrations |
| Cache / Memory | Redis 7 (Lettuce) |
| Testing | JUnit 5, Mockito, Testcontainers |
| Containerization | Docker + Docker Compose |
| Resilience | Resilience4j (retry, circuit breaker) |

---

## Project Structure

```
src/main/java/io/vinai/
├── VinAIApplication.java
├── agent/
│   ├── core/
│   │   ├── WineAgentOrchestrator.java   # OPE loop implementation
│   │   ├── AgentState.java              # Mutable state per cycle
│   │   ├── AgentPlan.java               # Structured plan with tool sequence
│   │   └── AgentResult.java             # Final output model
│   ├── memory/
│   │   └── AgentMemoryService.java      # Redis (short) + PG (long) memory
│   ├── planning/
│   │   └── WinePlanningService.java     # Query decomposition
│   └── tools/
│       ├── wine/                        # 6 domain tools
│       └── email/                       # Email delivery tool
├── config/
│   ├── AgentConfig.java                 # Tool registration for Claude
│   └── RedisConfig.java                 # Cache configuration
├── controller/
│   └── WineAgentController.java         # REST API + MCP endpoints
├── domain/
│   ├── model/                           # JPA entities
│   └── repository/                      # Spring Data repositories
├── guardrail/
│   ├── GuardrailService.java            # Safety checks
│   └── GuardrailViolation.java
├── mcp/
│   └── VinAIMcpServer.java              # MCP server implementation
└── util/
    └── GlobalExceptionHandler.java
```

---

## Environment Variables

| Variable | Required | Description |
|----------|----------|-------------|
| `ANTHROPIC_API_KEY` | ✅ | Your Anthropic API key |
| `DB_HOST` | ✅ | PostgreSQL host (default: localhost) |
| `DB_PASSWORD` | ✅ | PostgreSQL password |
| `REDIS_HOST` | ✅ | Redis host (default: localhost) |
| `MAIL_HOST` | Optional | SMTP host for email recommendations |
| `MAIL_USERNAME` | Optional | SMTP username |
| `MAIL_PASSWORD` | Optional | SMTP password |

---

## Testing

```bash
# Unit tests only
./mvnw test

# Unit + integration tests (requires Docker)
./mvnw test -Dgroups=integration

# Skip tests (build only)
./mvnw package -DskipTests
```

---

## Extending VinAI

### Add a new tool
1. Create a `@Component` class in `agent/tools/wine/`
2. Annotate methods with `@Tool(name = "...", description = "...")`
3. Register in `AgentConfig.wineTools()` via `ToolCallbacks.from(yourTool)`

Claude will automatically discover and use the new tool based on its description.

### Add a new MCP resource
1. Add a handler method in `VinAIMcpServer`
2. Add a route in `WineAgentController`
3. Register the resource URI in `getCapabilities()`

---

## License

MIT License — See [LICENSE](LICENSE)
