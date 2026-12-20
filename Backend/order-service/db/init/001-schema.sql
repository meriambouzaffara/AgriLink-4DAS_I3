-- Fresh MS3 databases only. The official MySQL image runs this file once,
-- when its dedicated data volume is empty. Do not apply it to an existing DB.
-- Existing databases use the reviewed db/migration/2026-12-10-external-uuid.sql.

CREATE TABLE commande (
    id BIGINT NOT NULL AUTO_INCREMENT,
    client_id BIGINT NOT NULL,
    external_order_id BINARY(16) NOT NULL,
    external_customer_id BINARY(16) NULL,
    delivery_address VARCHAR(500) NULL,
    delivery_id BINARY(16) NULL,
    date_commande DATETIME(6) NOT NULL,
    montant_total DECIMAL(15,3) NOT NULL,
    statut ENUM('PENDING','CONFIRMED','IN_PREPARATION','SHIPPED','DELIVERED','CANCELLED') NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_commande_external_order_id UNIQUE (external_order_id)
);

CREATE TABLE ligne_commande (
    id BIGINT NOT NULL AUTO_INCREMENT,
    commande_id BIGINT NOT NULL,
    produit_id BIGINT NOT NULL,
    quantite DECIMAL(15,3) NOT NULL,
    prix_unitaire DECIMAL(15,3) NOT NULL,
    sous_total DECIMAL(15,3) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_ligne_commande_commande FOREIGN KEY (commande_id)
        REFERENCES commande (id)
);
