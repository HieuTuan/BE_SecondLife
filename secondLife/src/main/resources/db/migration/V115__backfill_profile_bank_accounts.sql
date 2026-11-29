WITH latest AS (
    SELECT DISTINCT ON (w.user_id) w.user_id, trim(w.bank_code) AS bank_code,
           coalesce(nullif(trim(w.bank_name), ''), trim(w.bank_code)) AS bank_name,
           trim(w.account_number) AS account_number, trim(w.account_holder_name) AS account_holder_name
    FROM wallet_withdrawals w
    WHERE length(trim(w.bank_code)) BETWEEN 1 AND 20
      AND length(trim(w.account_number)) BETWEEN 1 AND 30
      AND length(trim(w.account_holder_name)) BETWEEN 1 AND 150
      AND NOT EXISTS (SELECT 1 FROM user_bank_accounts a WHERE a.user_id = w.user_id)
      AND NOT EXISTS (SELECT 1 FROM user_bank_account_history h WHERE h.user_id = w.user_id AND h.action = 'DELETED')
    ORDER BY w.user_id, w.created_at DESC, w.id DESC
), inserted AS (
    INSERT INTO user_bank_accounts(user_id, bank_code, bank_name, account_number, account_holder_name, is_primary)
    SELECT user_id, bank_code, bank_name, account_number, account_holder_name, true FROM latest
    ON CONFLICT (user_id, bank_code, bank_name, account_number) DO NOTHING
    RETURNING id, user_id, bank_code, bank_name, account_number, account_holder_name
)
INSERT INTO user_bank_account_history(user_id, bank_account_id, action, bank_code, bank_name, account_number, account_holder_name)
SELECT user_id, id, 'MIGRATION_BACKFILL', bank_code, bank_name, account_number, account_holder_name FROM inserted;
