CREATE TABLE IF NOT EXISTS promo_codes (
    id                          BIGSERIAL PRIMARY KEY,
    code                        VARCHAR(64)  NOT NULL,
    discount_type               VARCHAR(16)  NOT NULL,
    discount_value              NUMERIC(12,2) NOT NULL,
    valid_from                  TIMESTAMPTZ  NOT NULL,
    valid_to                    TIMESTAMPTZ  NOT NULL,
    min_order_amount            NUMERIC(12,2),
    total_usage_limit           INTEGER,
    used_count                  INTEGER      NOT NULL DEFAULT 0,
    one_per_user                BOOLEAN      NOT NULL DEFAULT FALSE,
    incompatible_with_discounts BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at                  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at                  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT ux_promo_codes_code UNIQUE (code),
    CONSTRAINT ck_promo_codes_type
        CHECK (discount_type IN ('PERCENT', 'FIXED')),
    CONSTRAINT ck_promo_codes_value_non_negative
        CHECK (discount_value >= 0),
    CONSTRAINT ck_promo_codes_percent_le_100
        CHECK (discount_type <> 'PERCENT' OR discount_value <= 100),
    CONSTRAINT ck_promo_codes_period
        CHECK (valid_to > valid_from),
    CONSTRAINT ck_promo_codes_min_amount
        CHECK (min_order_amount IS NULL OR min_order_amount >= 0),
    CONSTRAINT ck_promo_codes_usage_limit
        CHECK (total_usage_limit IS NULL OR total_usage_limit > 0),
    CONSTRAINT ck_promo_codes_used_count
        CHECK (used_count >= 0)
);

CREATE INDEX IF NOT EXISTS ix_promo_codes_code ON promo_codes (code);

CREATE TABLE IF NOT EXISTS promo_code_usages (
    id              BIGSERIAL PRIMARY KEY,
    promo_code_id   BIGINT       NOT NULL REFERENCES promo_codes (id),
    user_id         VARCHAR(128) NOT NULL,
    order_id        VARCHAR(128) NOT NULL,
    original_amount NUMERIC(12,2) NOT NULL,
    discount_amount NUMERIC(12,2) NOT NULL,
    final_amount    NUMERIC(12,2) NOT NULL,
    used_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT ck_promo_code_usages_amounts
        CHECK (original_amount >= 0
           AND discount_amount >= 0
           AND final_amount >= 0
           AND final_amount = original_amount - discount_amount)
);

CREATE INDEX IF NOT EXISTS ix_promo_code_usages_promo ON promo_code_usages (promo_code_id);
CREATE INDEX IF NOT EXISTS ix_promo_code_usages_user  ON promo_code_usages (user_id);

CREATE TABLE IF NOT EXISTS promo_code_user_usage (
    promo_code_id BIGINT       NOT NULL REFERENCES promo_codes (id),
    user_id       VARCHAR(128) NOT NULL,
    order_id      VARCHAR(128) NOT NULL,
    used_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    PRIMARY KEY (promo_code_id, user_id)
);
