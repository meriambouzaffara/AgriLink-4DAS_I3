-- Read-only checks after the migration; combine with verify-external-uuid.sql.
SELECT COUNT(*) AS orders,
       SUM(external_order_id IS NULL) AS missing_external_order_ids,
       COUNT(*) - COUNT(DISTINCT external_order_id) AS duplicate_or_null_external_order_ids,
       SUM(external_customer_id IS NULL) AS missing_external_customer_ids
FROM commande;

SELECT id, HEX(external_order_id) AS external_order_id_hex,
       HEX(external_customer_id) AS external_customer_id_hex
FROM commande ORDER BY id;

SELECT COLUMN_NAME, COLUMN_TYPE, IS_NULLABLE, COLUMN_KEY
FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'commande'
  AND COLUMN_NAME IN ('id', 'client_id', 'delivery_id', 'external_order_id', 'external_customer_id')
ORDER BY ORDINAL_POSITION;

SELECT INDEX_NAME, NON_UNIQUE, COLUMN_NAME
FROM information_schema.STATISTICS
WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'commande'
ORDER BY INDEX_NAME, SEQ_IN_INDEX;
