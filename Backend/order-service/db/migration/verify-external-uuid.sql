-- Read-only checks, run before and after the migration and compare results.
SELECT COUNT(*) AS orders, COUNT(DISTINCT client_id) AS customers,
       SUM(delivery_address IS NULL) AS missing_addresses,
       SUM(delivery_id IS NULL) AS missing_delivery_ids
FROM commande;

SELECT COUNT(*) AS order_lines FROM ligne_commande;

SELECT COUNT(*) AS orphan_lines
FROM ligne_commande l LEFT JOIN commande c ON c.id = l.commande_id
WHERE c.id IS NULL;

SELECT id, client_id, montant_total, statut, HEX(delivery_id) AS delivery_id_hex,
       CHAR_LENGTH(delivery_address) AS address_length
FROM commande ORDER BY id;

SELECT id, commande_id, produit_id, quantite, prix_unitaire, sous_total
FROM ligne_commande ORDER BY id;

SELECT CONSTRAINT_NAME, CONSTRAINT_TYPE
FROM information_schema.TABLE_CONSTRAINTS
WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME IN ('commande', 'ligne_commande')
ORDER BY TABLE_NAME, CONSTRAINT_NAME;
