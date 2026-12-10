-- Run manually against the selected MS3 database after a backup and approval.
-- MariaDB DDL implicitly commits. Do not run this on agrilink_orders without separate authorization.
-- UUID text is stored as the canonical 16 bytes: UNHEX(REPLACE(uuid_text, '-', '')).
-- Existing external UUID values and all existing customer IDs are preserved.

ALTER TABLE commande
    ADD COLUMN IF NOT EXISTS external_order_id BINARY(16) NULL,
    ADD COLUMN IF NOT EXISTS external_customer_id BINARY(16) NULL;

UPDATE commande
SET external_order_id = UNHEX(REPLACE(UUID(), '-', ''))
WHERE external_order_id IS NULL;

-- A duplicate existing value makes this statement fail; do not bypass the failure.
ALTER TABLE commande
    ADD UNIQUE INDEX IF NOT EXISTS uk_commande_external_order_id (external_order_id);

-- A remaining null makes this statement fail; do not bypass the failure.
ALTER TABLE commande
    MODIFY COLUMN external_order_id BINARY(16) NOT NULL;
