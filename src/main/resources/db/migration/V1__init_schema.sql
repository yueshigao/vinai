-- Wine Intelligence Agent Schema

CREATE EXTENSION IF NOT EXISTS "uuid-ossp";
CREATE EXTENSION IF NOT EXISTS pg_trgm;

-- ============================================================
-- Core Wine Domain Tables
-- ============================================================

CREATE TABLE regions (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    name VARCHAR(100) NOT NULL UNIQUE,
    country VARCHAR(100) NOT NULL,
    sub_region VARCHAR(100),
    description TEXT,
    climate_type VARCHAR(50),
    soil_types TEXT[],
    primary_grapes TEXT[],
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE grape_varieties (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    name VARCHAR(100) NOT NULL UNIQUE,
    synonyms TEXT[],
    color VARCHAR(10) NOT NULL CHECK (color IN ('RED', 'WHITE', 'ROSE', 'ORANGE')),
    origin_country VARCHAR(100),
    flavor_profile TEXT[],
    typical_aromas TEXT[],
    body VARCHAR(20),
    tannin_level VARCHAR(20),
    acidity_level VARCHAR(20),
    created_at TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE wines (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    name VARCHAR(200) NOT NULL,
    producer VARCHAR(200) NOT NULL,
    region_id UUID REFERENCES regions(id),
    grape_variety_ids UUID[],
    wine_type VARCHAR(20) NOT NULL CHECK (wine_type IN ('RED', 'WHITE', 'ROSE', 'SPARKLING', 'DESSERT', 'FORTIFIED')),
    vintage_year INTEGER,
    alcohol_percentage DECIMAL(4,2),
    description TEXT,
    label_image_url VARCHAR(500),
    vivino_id VARCHAR(100),
    average_rating DECIMAL(3,1),
    num_ratings INTEGER DEFAULT 0,
    avg_price_usd DECIMAL(10,2),
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE vintage_scores (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    region_id UUID NOT NULL REFERENCES regions(id),
    year INTEGER NOT NULL,
    overall_score INTEGER CHECK (overall_score BETWEEN 50 AND 100),
    parker_score INTEGER CHECK (parker_score BETWEEN 50 AND 100),
    suckling_score INTEGER CHECK (suckling_score BETWEEN 50 AND 100),
    decanter_score INTEGER CHECK (decanter_score BETWEEN 50 AND 100),
    quality_description TEXT,
    drinking_window_start INTEGER,
    drinking_window_end INTEGER,
    weather_notes TEXT,
    created_at TIMESTAMPTZ DEFAULT NOW(),
    UNIQUE(region_id, year)
);

CREATE TABLE tasting_notes (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    wine_id UUID NOT NULL REFERENCES wines(id),
    critic_name VARCHAR(100),
    source VARCHAR(100),
    score INTEGER CHECK (score BETWEEN 50 AND 100),
    note_text TEXT NOT NULL,
    nose_notes TEXT[],
    palate_notes TEXT[],
    finish_notes TEXT[],
    reviewed_at DATE,
    created_at TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE food_pairings (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    dish_name VARCHAR(200) NOT NULL,
    cuisine_type VARCHAR(100),
    wine_type VARCHAR(20),
    grape_varieties TEXT[],
    pairing_strength VARCHAR(20) CHECK (pairing_strength IN ('EXCELLENT', 'GOOD', 'ACCEPTABLE', 'POOR')),
    pairing_notes TEXT,
    created_at TIMESTAMPTZ DEFAULT NOW()
);

-- ============================================================
-- User & Memory Tables
-- ============================================================

CREATE TABLE users (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    email VARCHAR(255) NOT NULL UNIQUE,
    display_name VARCHAR(100),
    birth_year INTEGER,
    age_verified BOOLEAN DEFAULT FALSE,
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE user_preferences (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    preferred_wine_types TEXT[],
    preferred_regions TEXT[],
    preferred_grapes TEXT[],
    avoided_characteristics TEXT[],
    flavor_preferences JSONB,
    max_budget_usd DECIMAL(10,2),
    occasions TEXT[],
    notes TEXT,
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ DEFAULT NOW(),
    UNIQUE(user_id)
);

CREATE TABLE agent_memory (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id UUID REFERENCES users(id),
    memory_type VARCHAR(50) NOT NULL CHECK (memory_type IN ('SHORT_TERM', 'LONG_TERM', 'SEMANTIC')),
    key VARCHAR(200) NOT NULL,
    value JSONB NOT NULL,
    context TEXT,
    relevance_score DECIMAL(3,2) DEFAULT 1.0,
    expires_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ DEFAULT NOW(),
    accessed_at TIMESTAMPTZ DEFAULT NOW()
);

CREATE INDEX idx_agent_memory_user ON agent_memory(user_id);
CREATE INDEX idx_agent_memory_type ON agent_memory(memory_type);
CREATE INDEX idx_agent_memory_key ON agent_memory(key);

-- ============================================================
-- Agent Session Tables
-- ============================================================

CREATE TABLE research_sessions (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id UUID REFERENCES users(id),
    session_token VARCHAR(100) NOT NULL UNIQUE,
    query TEXT NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'PLANNING', 'EXECUTING', 'REFLECTING', 'COMPLETED', 'FAILED', 'TIMEOUT')),
    plan JSONB,
    result JSONB,
    tool_calls_count INTEGER DEFAULT 0,
    reflection_cycles INTEGER DEFAULT 0,
    started_at TIMESTAMPTZ DEFAULT NOW(),
    completed_at TIMESTAMPTZ,
    error_message TEXT
);

CREATE TABLE agent_actions (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    session_id UUID NOT NULL REFERENCES research_sessions(id) ON DELETE CASCADE,
    action_type VARCHAR(50) NOT NULL CHECK (action_type IN ('PLAN', 'TOOL_CALL', 'REFLECT', 'SYNTHESIZE', 'CLARIFY')),
    tool_name VARCHAR(100),
    tool_input JSONB,
    tool_output JSONB,
    reasoning TEXT,
    duration_ms INTEGER,
    success BOOLEAN DEFAULT TRUE,
    error_message TEXT,
    created_at TIMESTAMPTZ DEFAULT NOW()
);

CREATE INDEX idx_actions_session ON agent_actions(session_id);
CREATE INDEX idx_actions_type ON agent_actions(action_type);
CREATE INDEX idx_sessions_user ON research_sessions(user_id);
CREATE INDEX idx_sessions_status ON research_sessions(status);

-- ============================================================
-- Wine Recommendations Table
-- ============================================================

CREATE TABLE recommendations (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    session_id UUID NOT NULL REFERENCES research_sessions(id),
    user_id UUID REFERENCES users(id),
    wine_id UUID REFERENCES wines(id),
    wine_name VARCHAR(200),
    reasoning TEXT NOT NULL,
    confidence_score DECIMAL(3,2),
    estimated_price_usd DECIMAL(10,2),
    recommendation_rank INTEGER,
    emailed BOOLEAN DEFAULT FALSE,
    emailed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ DEFAULT NOW()
);

-- ============================================================
-- Seed Data
-- ============================================================

INSERT INTO regions (name, country, sub_region, climate_type, primary_grapes) VALUES
('Bordeaux', 'France', 'Left Bank', 'Oceanic', ARRAY['Cabernet Sauvignon', 'Merlot', 'Cabernet Franc']),
('Burgundy', 'France', 'Côte d''Or', 'Continental', ARRAY['Pinot Noir', 'Chardonnay']),
('Napa Valley', 'USA', 'California', 'Mediterranean', ARRAY['Cabernet Sauvignon', 'Merlot', 'Chardonnay']),
('Barolo', 'Italy', 'Piedmont', 'Continental', ARRAY['Nebbiolo']),
('Rioja', 'Spain', 'La Rioja', 'Continental', ARRAY['Tempranillo', 'Garnacha']),
('Champagne', 'France', 'Épernay', 'Cool Continental', ARRAY['Chardonnay', 'Pinot Noir', 'Pinot Meunier']),
('Tuscany', 'Italy', 'Chianti Classico', 'Mediterranean', ARRAY['Sangiovese', 'Cabernet Sauvignon']),
('Rhône Valley', 'France', 'Northern Rhône', 'Continental', ARRAY['Syrah', 'Grenache', 'Mourvèdre']),
('Mosel', 'Germany', 'Middle Mosel', 'Cool Continental', ARRAY['Riesling']),
('Mendoza', 'Argentina', 'Luján de Cuyo', 'Semi-arid', ARRAY['Malbec', 'Cabernet Sauvignon']);

INSERT INTO grape_varieties (name, color, origin_country, body, tannin_level, acidity_level, flavor_profile) VALUES
('Cabernet Sauvignon', 'RED', 'France', 'FULL', 'HIGH', 'MEDIUM', ARRAY['blackcurrant', 'cedar', 'tobacco', 'black cherry']),
('Pinot Noir', 'RED', 'France', 'LIGHT', 'LOW', 'HIGH', ARRAY['cherry', 'raspberry', 'earthiness', 'spice']),
('Chardonnay', 'WHITE', 'France', 'FULL', 'NONE', 'MEDIUM', ARRAY['apple', 'pear', 'vanilla', 'butter', 'oak']),
('Nebbiolo', 'RED', 'Italy', 'FULL', 'HIGH', 'HIGH', ARRAY['cherry', 'rose', 'tar', 'leather', 'truffle']),
('Malbec', 'RED', 'France', 'FULL', 'MEDIUM', 'MEDIUM', ARRAY['plum', 'blackberry', 'violet', 'chocolate']),
('Riesling', 'WHITE', 'Germany', 'LIGHT', 'NONE', 'HIGH', ARRAY['peach', 'apricot', 'lime', 'petrol', 'floral']),
('Syrah', 'RED', 'France', 'FULL', 'HIGH', 'MEDIUM', ARRAY['blackberry', 'pepper', 'smoke', 'olive']),
('Sauvignon Blanc', 'WHITE', 'France', 'LIGHT', 'NONE', 'HIGH', ARRAY['grapefruit', 'grass', 'gooseberry', 'mineral']),
('Sangiovese', 'RED', 'Italy', 'MEDIUM', 'HIGH', 'HIGH', ARRAY['cherry', 'tomato', 'leather', 'herbs']),
('Tempranillo', 'RED', 'Spain', 'MEDIUM', 'MEDIUM', 'MEDIUM', ARRAY['strawberry', 'plum', 'vanilla', 'cedar']);

INSERT INTO food_pairings (dish_name, cuisine_type, wine_type, grape_varieties, pairing_strength, pairing_notes) VALUES
('Ribeye Steak', 'American', 'RED', ARRAY['Cabernet Sauvignon', 'Malbec', 'Syrah'], 'EXCELLENT', 'Full-bodied reds with firm tannins cut through the fat and complement the umami'),
('Salmon', 'International', 'WHITE', ARRAY['Chardonnay', 'Pinot Noir'], 'EXCELLENT', 'Rich Chardonnay or light Pinot Noir matches the oiliness of salmon'),
('Truffle Pasta', 'Italian', 'RED', ARRAY['Nebbiolo', 'Pinot Noir'], 'EXCELLENT', 'Earthy reds with terroir expression echo the earthiness of truffles'),
('Oysters', 'French', 'WHITE', ARRAY['Chardonnay', 'Riesling', 'Sauvignon Blanc'], 'EXCELLENT', 'Crisp, mineral whites with high acidity cleanse the palate'),
('Lamb Chops', 'Mediterranean', 'RED', ARRAY['Cabernet Sauvignon', 'Syrah', 'Tempranillo'], 'EXCELLENT', 'Herbaceous and tannic reds complement the gaminess of lamb'),
('Soft Cheese', 'French', 'WHITE', ARRAY['Chardonnay', 'Riesling'], 'EXCELLENT', 'White wines with acidity cut through the creaminess of soft cheese'),
('Dark Chocolate', 'International', 'RED', ARRAY['Malbec', 'Syrah'], 'GOOD', 'Rich dark fruit and cocoa notes in the wine mirror the chocolate'),
('Mushroom Risotto', 'Italian', 'RED', ARRAY['Pinot Noir', 'Nebbiolo'], 'EXCELLENT', 'Earthy Pinot Noir or Nebbiolo pairs beautifully with umami-rich mushrooms'),
('Sushi', 'Japanese', 'WHITE', ARRAY['Riesling', 'Sauvignon Blanc'], 'GOOD', 'Delicate, crisp whites complement the subtle flavors without overwhelming'),
('Roast Chicken', 'French', 'WHITE', ARRAY['Chardonnay'], 'EXCELLENT', 'Full-bodied Chardonnay matches the richness of roast chicken perfectly');
