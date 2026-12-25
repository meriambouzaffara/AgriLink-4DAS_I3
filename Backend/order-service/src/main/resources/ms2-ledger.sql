-- Additive bootstrap for existing volumes. Hibernate still validates the schema.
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
