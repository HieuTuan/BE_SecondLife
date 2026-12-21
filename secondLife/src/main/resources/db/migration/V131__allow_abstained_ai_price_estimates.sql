-- V130: Allow Honest Abstain records (abstained = TRUE with NULL prices) in ai_price_estimates
-- Keeps strict positive and min <= suggested <= max validation for non-abstained estimates.

ALTER TABLE ai_price_estimates
    DROP CONSTRAINT IF EXISTS ck_ai_estimate_valid_request;

ALTER TABLE ai_price_estimates
    ADD CONSTRAINT ck_ai_estimate_valid_request CHECK (
        request_id IS NULL OR (
            input_fingerprint IS NOT NULL
            AND input_snapshot IS NOT NULL
            AND model_version IS NOT NULL
            AND created_at IS NOT NULL
            AND (
                (
                    abstained = TRUE
                    AND fair_price_min IS NULL
                    AND fair_price_max IS NULL
                    AND suggested_price IS NULL
                )
                OR (
                    abstained = FALSE
                    AND fair_price_min IS NOT NULL
                    AND fair_price_max IS NOT NULL
                    AND suggested_price IS NOT NULL
                    AND fair_price_min > 0
                    AND fair_price_min <= suggested_price
                    AND suggested_price <= fair_price_max
                )
            )
        )
    );
