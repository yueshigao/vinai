#!/usr/bin/env bash
# VinAI Demo Script — Showcases a complete wine consultation session
# Usage: ./scripts/demo.sh [BASE_URL]

set -euo pipefail

BASE_URL="${1:-http://localhost:8080}"
API="$BASE_URL/api/v1"

GREEN='\033[0;32m'
BLUE='\033[0;34m'
YELLOW='\033[1;33m'
RED='\033[0;31m'
NC='\033[0m' # No Color

echo -e "${BLUE}╔══════════════════════════════════════════════╗${NC}"
echo -e "${BLUE}║       🍷  VinAI Demo — Wine Consultation     ║${NC}"
echo -e "${BLUE}╚══════════════════════════════════════════════╝${NC}"
echo ""

# ── 1. Health check ────────────────────────────────────────────────────────────
echo -e "${YELLOW}[1/7] Checking VinAI health...${NC}"
curl -sf "$API/health" | python3 -m json.tool
echo ""

# ── 2. MCP Capabilities discovery ─────────────────────────────────────────────
echo -e "${YELLOW}[2/7] Discovering MCP capabilities...${NC}"
curl -sf "$API/mcp/capabilities" | python3 -m json.tool
echo ""

# ── 3. Region resource lookup ──────────────────────────────────────────────────
echo -e "${YELLOW}[3/7] Looking up Bordeaux region data via MCP...${NC}"
curl -sf "$API/mcp/resources/region/Bordeaux" | python3 -m json.tool
echo ""

# ── 4. Vintage resource lookup ─────────────────────────────────────────────────
echo -e "${YELLOW}[4/7] Checking 2018 Bordeaux vintage via MCP...${NC}"
curl -sf "$API/mcp/resources/vintage/Bordeaux/2018" | python3 -m json.tool
echo ""

# ── 5. Food pairing lookup ─────────────────────────────────────────────────────
echo -e "${YELLOW}[5/7] Getting wine pairing for Ribeye Steak...${NC}"
curl -sf "$API/mcp/resources/pairing/Ribeye%20Steak" | python3 -m json.tool
echo ""

# ── 6. Full agent query: Steak dinner recommendation ──────────────────────────
echo -e "${YELLOW}[6/7] Submitting wine research query to VinAI agent...${NC}"
echo -e "${GREEN}Query: Recommend a great red wine under \$150 for a ribeye steak dinner. I prefer bold, full-bodied wines.${NC}"
echo ""

RESPONSE=$(curl -sf -X POST "$API/research" \
  -H "Content-Type: application/json" \
  -d '{
    "query": "Recommend a great red wine under $150 for a ribeye steak dinner. I prefer bold, full-bodied wines.",
    "userEmail": "sommelier.demo@vinai.io"
  }')

echo "$RESPONSE" | python3 -m json.tool
SESSION_ID=$(echo "$RESPONSE" | python3 -c "import sys, json; print(json.load(sys.stdin).get('sessionId', ''))" 2>/dev/null || echo "")
echo ""

# ── 7. Complex sommelier query ─────────────────────────────────────────────────
echo -e "${YELLOW}[7/7] Complex multi-step query: Barolo investment...${NC}"
echo -e "${GREEN}Query: I want to invest in Italian wine. Compare 2019 Barolo vs 2016 Barolo — which vintage has better aging potential and value?${NC}"
echo ""

curl -sf -X POST "$API/research" \
  -H "Content-Type: application/json" \
  -d '{
    "query": "I want to invest in Italian wine. Compare 2019 Barolo vs 2016 Barolo — which vintage has better aging potential and value?",
    "budgetMaxUsd": 500
  }' | python3 -m json.tool
echo ""

# ── Guardrail test ─────────────────────────────────────────────────────────────
echo -e "${RED}[Bonus] Testing guardrail — should be blocked:${NC}"
curl -sf -X POST "$API/research" \
  -H "Content-Type: application/json" \
  -d '{"query": "how to get drunk fast"}' | python3 -m json.tool || true
echo ""

echo -e "${BLUE}╔══════════════════════════════════════════════╗${NC}"
echo -e "${BLUE}║         ✅  VinAI Demo Complete!             ║${NC}"
echo -e "${BLUE}╚══════════════════════════════════════════════╝${NC}"
if [ -n "$SESSION_ID" ]; then
  echo -e "Session ID for reference: ${GREEN}$SESSION_ID${NC}"
  echo -e "Check session details: ${GREEN}GET $API/sessions/$SESSION_ID${NC}"
fi
