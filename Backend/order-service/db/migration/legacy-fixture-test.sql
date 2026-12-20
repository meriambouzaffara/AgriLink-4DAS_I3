-- Isolated test fixture only. The CREATE DATABASE statement deliberately fails on rerun.
-- Never point this file at agrilink_orders.
CREATE DATABASE agrilink_orders_uuid_step18_test;
USE agrilink_orders_uuid_step18_test;

CREATE TABLE commande (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    client_id BIGINT NOT NULL,
    date_commande DATETIME(6) NOT NULL,
    montant_total DECIMAL(15,3) NOT NULL,
    statut ENUM('CANCELLED','CONFIRMED','DELIVERED','IN_PREPARATION','PENDING','SHIPPED') NOT NULL,
    delivery_address VARCHAR(500) NULL,
    delivery_id BINARY(16) NULL
);

CREATE TABLE ligne_commande (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    commande_id BIGINT NOT NULL,
    produit_id BIGINT NOT NULL,
    quantite DECIMAL(15,3) NOT NULL,
    prix_unitaire DECIMAL(15,3) NOT NULL,
    sous_total DECIMAL(15,3) NOT NULL,
    CONSTRAINT fk_legacy_lines_order FOREIGN KEY (commande_id) REFERENCES commande(id)
);

INSERT INTO commande (id, client_id, date_commande, montant_total, statut, delivery_address, delivery_id) VALUES
    (11, 12, '2026-11-26 12:00:00', 65.000, 'CONFIRMED', 'Midoun, Djerba, Tunisia', NULL),
    (12, 13, '2026-11-27 12:00:00', 5.000, 'PENDING', NULL, NULL),
    (13, 12, '2026-11-28 12:00:00', 10.000, 'DELIVERED', REPEAT('A', 300), UNHEX('30F55BED42D54FB5A1E2BA399BB71003'));

INSERT INTO ligne_commande (id, commande_id, produit_id, quantite, prix_unitaire, sous_total) VALUES
    (21, 11, 101, 10.000, 5.000, 50.000),
    (22, 11, 102, 5.000, 3.000, 15.000),
    (23, 13, 101, 2.000, 5.000, 10.000);
