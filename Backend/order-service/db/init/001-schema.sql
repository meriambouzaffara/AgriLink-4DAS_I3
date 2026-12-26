-- Fresh MS3 databases only. The official MySQL image runs this file once,
-- when its dedicated data volume is empty. Do not apply it to an existing DB.
-- Existing databases use the reviewed db/migration/2026-12-10-external-uuid.sql.

CREATE TABLE IF NOT EXISTS commande (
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

CREATE TABLE IF NOT EXISTS ligne_commande (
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

CREATE TABLE IF NOT EXISTS ms3_ms2_offer_references (
    produit_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    offer_uuid VARCHAR(36) NOT NULL UNIQUE,
    product_uuid VARCHAR(36) NOT NULL,
    farmer_uuid VARCHAR(36) NOT NULL,
    product_name VARCHAR(120) NOT NULL,
    category VARCHAR(64) NOT NULL,
    image_url VARCHAR(2048),
    last_unit_price DECIMAL(15,3) NOT NULL,
    updated_at DATETIME(6) NOT NULL
) AUTO_INCREMENT=1000;

CREATE TABLE IF NOT EXISTS ms3_order_stock_reservations (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    produit_id BIGINT NOT NULL,
    offer_uuid VARCHAR(36) NOT NULL,
    quantity DECIMAL(15,3) NOT NULL CHECK (quantity > 0),
    status VARCHAR(16) NOT NULL CHECK (status IN ('RESERVED','RELEASED')),
    created_at DATETIME(6) NOT NULL,
    released_at DATETIME(6),
    UNIQUE (order_id, produit_id),
    FOREIGN KEY (order_id) REFERENCES commande(id),
    FOREIGN KEY (produit_id) REFERENCES ms3_ms2_offer_references(produit_id),
    INDEX ix_reservation_offer_status (offer_uuid, status)
);
