-- V129: Hybrid RAG 3-Tier AI Valuation Policy, Admin Market References, Web Grounding Cache & Audit Metadata

CREATE TABLE IF NOT EXISTS ai_valuation_policies (
    id                                  UUID PRIMARY KEY,
    policy_key                          VARCHAR(40) NOT NULL UNIQUE,
    min_comparable_samples              INTEGER NOT NULL DEFAULT 3,
    comparable_lookback_days            INTEGER NOT NULL DEFAULT 180,
    google_search_grounding_enabled     BOOLEAN NOT NULL DEFAULT TRUE,
    google_search_cache_ttl_hours       INTEGER NOT NULL DEFAULT 72,
    google_search_daily_limit           INTEGER NOT NULL DEFAULT 50,
    google_search_timeout_ms            INTEGER NOT NULL DEFAULT 8000,
    abstain_when_insufficient_evidence  BOOLEAN NOT NULL DEFAULT TRUE,
    max_guardrail_deviation_percent     INTEGER NOT NULL DEFAULT 35,
    default_annual_depreciation_rate    NUMERIC(5,4) NOT NULL DEFAULT 0.1500,
    updated_by                          UUID REFERENCES users(id),
    updated_at                          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

INSERT INTO ai_valuation_policies (
    id,
    policy_key,
    min_comparable_samples,
    comparable_lookback_days,
    google_search_grounding_enabled,
    google_search_cache_ttl_hours,
    google_search_daily_limit,
    google_search_timeout_ms,
    abstain_when_insufficient_evidence,
    max_guardrail_deviation_percent,
    default_annual_depreciation_rate,
    updated_at
)
VALUES (
    '22222222-2222-4222-8222-222222222129',
    'DEFAULT',
    3,
    180,
    TRUE,
    72,
    50,
    8000,
    TRUE,
    35,
    0.1500,
    NOW()
)
ON CONFLICT (policy_key) DO NOTHING;

CREATE TABLE IF NOT EXISTS valuation_market_references (
    id                  UUID PRIMARY KEY,
    category_id         UUID REFERENCES categories(id) ON DELETE SET NULL,
    item_id             UUID REFERENCES items(id) ON DELETE SET NULL,
    brand               VARCHAR(120),
    model_keyword       VARCHAR(200) NOT NULL,
    search_keywords     TEXT,
    new_retail_price    NUMERIC(18,2),
    used_price_min      NUMERIC(18,2) NOT NULL,
    used_price_max      NUMERIC(18,2) NOT NULL,
    pricing_regime      VARCHAR(40) NOT NULL DEFAULT 'STANDARD_DEPRECIATION',
    source_name         VARCHAR(160) NOT NULL,
    source_url          TEXT,
    reference_date      DATE NOT NULL DEFAULT CURRENT_DATE,
    notes               TEXT,
    active              BOOLEAN NOT NULL DEFAULT TRUE,
    created_by          UUID REFERENCES users(id),
    updated_by          UUID REFERENCES users(id),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_valuation_market_ref_item_active
    ON valuation_market_references (item_id, active);

CREATE INDEX IF NOT EXISTS idx_valuation_market_ref_category_active
    ON valuation_market_references (category_id, active);

CREATE INDEX IF NOT EXISTS idx_valuation_market_ref_regime
    ON valuation_market_references (pricing_regime);

CREATE TABLE IF NOT EXISTS valuation_web_grounding_cache (
    id              UUID PRIMARY KEY,
    cache_key       VARCHAR(255) NOT NULL UNIQUE,
    item_id         UUID REFERENCES items(id) ON DELETE SET NULL,
    query_text      TEXT NOT NULL,
    estimated_min   NUMERIC(18,2),
    estimated_max   NUMERIC(18,2),
    sources_json    TEXT,
    hit_count       INTEGER NOT NULL DEFAULT 0,
    fetched_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at      TIMESTAMPTZ NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_valuation_web_cache_expires
    ON valuation_web_grounding_cache (expires_at);

CREATE INDEX IF NOT EXISTS idx_valuation_web_cache_fetched
    ON valuation_web_grounding_cache (fetched_at DESC);

ALTER TABLE items
    ADD COLUMN IF NOT EXISTS pricing_regime VARCHAR(40) NOT NULL DEFAULT 'STANDARD_DEPRECIATION',
    ADD COLUMN IF NOT EXISTS annual_depreciation_rate NUMERIC(5,4);

ALTER TABLE ai_price_estimates
    ADD COLUMN IF NOT EXISTS confidence_level VARCHAR(30),
    ADD COLUMN IF NOT EXISTS confidence_score INTEGER,
    ADD COLUMN IF NOT EXISTS pricing_regime VARCHAR(40),
    ADD COLUMN IF NOT EXISTS abstained BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS guardrail_applied BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS guardrail_note TEXT,
    ADD COLUMN IF NOT EXISTS evidence_summary TEXT,
    ADD COLUMN IF NOT EXISTS evidence_json TEXT,
    ADD COLUMN IF NOT EXISTS comparable_count INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS benchmark_count INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS web_source_count INTEGER NOT NULL DEFAULT 0;

-- Seed representative market references (Standard Depreciation, Market Indexed, Appreciating / Collectible)
INSERT INTO valuation_market_references (
    id, brand, model_keyword, search_keywords, new_retail_price, used_price_min, used_price_max,
    pricing_regime, source_name, source_url, reference_date, notes, active, created_at, updated_at
)
VALUES
(
    '33333333-3333-4333-8333-333333330001',
    'Daikin',
    'Inverter 1HP',
    'may lanh dieu hoa daikin inverter 1hp 9000btu ftka ftkb',
    9800000.00,
    4200000.00,
    6800000.00,
    'STANDARD_DEPRECIATION',
    'Tham chiếu thị trường Điện máy Xanh & Chợ Tốt VN',
    'https://www.dienmayxanh.com/may-lanh-daikin',
    CURRENT_DATE,
    'Đồ gia dụng phổ thông áp dụng khấu hao chuẩn theo tuổi đời và ngoại quan.',
    TRUE,
    NOW(),
    NOW()
),
(
    '33333333-3333-4333-8333-333333330002',
    'Panasonic',
    'Tủ lạnh Inverter 255L - 322L',
    'tu lanh panasonic inverter 255l 268l 322l ngan dong mem',
    11500000.00,
    4800000.00,
    7800000.00,
    'STANDARD_DEPRECIATION',
    'Tham chiếu thị trường Điện máy Chợ Lớn & giao dịch đồ cũ HCM/HN',
    'https://dienmaycholon.com/tu-lanh-panasonic',
    CURRENT_DATE,
    'Khấu hao đều ~15%/năm; máy còn nguyên tem nén và ron kín giữ giá tốt hơn.',
    TRUE,
    NOW(),
    NOW()
),
(
    '33333333-3333-4333-8333-333333330003',
    'Dyson',
    'V11 / V12 / V15 Detect',
    'may hut bui cam tay dyson v11 v12 v15 detect slim absolute',
    17900000.00,
    6500000.00,
    12500000.00,
    'MARKET_INDEXED',
    'Khảo sát thị trường máy hút bụi cao cấp Việt Nam',
    'https://www.dyson.vn',
    CURRENT_DATE,
    'Giá phụ thuộc mạnh vào tình trạng pin, đầy đủ đầu hút và tỷ giá hàng nhập khẩu.',
    TRUE,
    NOW(),
    NOW()
),
(
    '33333333-3333-4333-8333-333333330004',
    'La Pavoni',
    'Europiccola / Professional Vintage Espresso',
    'may pha ca phe la pavoni europiccola professional vintage lever espresso',
    24000000.00,
    18000000.00,
    36000000.00,
    'APPRECIATING_OR_COLLECTIBLE',
    'Cộng đồng Espresso cổ điển & sàn sưu tầm thiết bị pha chế',
    'https://www.lapavoni.com',
    CURRENT_DATE,
    'Dòng máy đòn bẩy thủ công Ý bản cổ điển có thể giữ giá hoặc tăng giá theo độ nguyên bản, không áp khấu hao năm.',
    TRUE,
    NOW(),
    NOW()
)
ON CONFLICT (id) DO NOTHING;
