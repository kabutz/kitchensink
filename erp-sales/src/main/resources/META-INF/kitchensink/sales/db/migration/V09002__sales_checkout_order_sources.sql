-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.

-- Remove V09001's inline source_type check and replace its named consistency check below.
ALTER TABLE sales_order DROP CONSTRAINT CONSTRAINT_1E0EE2;
ALTER TABLE sales_order DROP CONSTRAINT sales_order_source_ck;

ALTER TABLE sales_order ADD CONSTRAINT sales_order_source_ck CHECK (
    (source_type = 'DIRECT' AND quotation_id IS NULL AND quotation_revision IS NULL
        AND quotation_conversion_id IS NULL)
    OR
    (source_type = 'QUOTE' AND quotation_id IS NOT NULL AND quotation_revision > 0
        AND quotation_conversion_id IS NOT NULL)
    OR
    (source_type = 'CHECKOUT' AND quotation_id IS NULL AND quotation_revision IS NULL
        AND quotation_conversion_id IS NULL)
);

CREATE TABLE sales_order_checkout_source (
    entity_id BIGINT NOT NULL,
    order_id BIGINT NOT NULL,
    source_checkout_id BIGINT NOT NULL CHECK (source_checkout_id > 0),
    source_actor_id VARCHAR(40) NOT NULL,
    source_snapshot_version INTEGER NOT NULL CHECK (source_snapshot_version = 1),
    account_id BIGINT NOT NULL CHECK (account_id > 0),
    account_reference VARCHAR(40) NOT NULL,
    account_name VARCHAR(120) NOT NULL,
    price_book_id BIGINT NOT NULL CHECK (price_book_id > 0),
    priced_on DATE NOT NULL,
    source_currency CHAR(3) NOT NULL,
    currency CHAR(3) NOT NULL,
    functional_currency CHAR(3) NOT NULL,
    fx_rate DECIMAL(19, 8) NOT NULL CHECK (fx_rate > 0),
    fx_as_of DATE,
    bill_to_address_id BIGINT NOT NULL CHECK (bill_to_address_id > 0),
    bill_to_revision INTEGER NOT NULL CHECK (bill_to_revision > 0),
    bill_to_line1 VARCHAR(160) NOT NULL,
    bill_to_line2 VARCHAR(160) NOT NULL,
    bill_to_city VARCHAR(120) NOT NULL,
    bill_to_region VARCHAR(120) NOT NULL,
    bill_to_postal_code VARCHAR(40) NOT NULL,
    bill_to_country_code CHAR(2) NOT NULL,
    ship_to_address_id BIGINT NOT NULL CHECK (ship_to_address_id > 0),
    ship_to_revision INTEGER NOT NULL CHECK (ship_to_revision > 0),
    ship_to_line1 VARCHAR(160) NOT NULL,
    ship_to_line2 VARCHAR(160) NOT NULL,
    ship_to_city VARCHAR(120) NOT NULL,
    ship_to_region VARCHAR(120) NOT NULL,
    ship_to_postal_code VARCHAR(40) NOT NULL,
    ship_to_country_code CHAR(2) NOT NULL,
    shipping_option_code VARCHAR(40) NOT NULL,
    shipping_method_code VARCHAR(40) NOT NULL,
    shipping_description VARCHAR(160) NOT NULL,
    shipping_source_net DECIMAL(19, 2) NOT NULL CHECK (shipping_source_net >= 0),
    shipping_source_tax DECIMAL(19, 2) NOT NULL CHECK (shipping_source_tax >= 0),
    shipping_source_gross DECIMAL(19, 2) NOT NULL CHECK (shipping_source_gross >= 0),
    shipping_net DECIMAL(19, 2) NOT NULL CHECK (shipping_net >= 0),
    shipping_tax DECIMAL(19, 2) NOT NULL CHECK (shipping_tax >= 0),
    shipping_gross DECIMAL(19, 2) NOT NULL CHECK (shipping_gross >= 0),
    shipping_tax_category VARCHAR(30) NOT NULL,
    shipping_tax_rule_id BIGINT NOT NULL CHECK (shipping_tax_rule_id > 0),
    shipping_tax_rate DECIMAL(9, 4) NOT NULL CHECK (shipping_tax_rate >= 0),
    shipping_tax_inclusive BOOLEAN NOT NULL,
    source_merchandise_net DECIMAL(19, 2) NOT NULL CHECK (source_merchandise_net >= 0),
    source_merchandise_tax DECIMAL(19, 2) NOT NULL CHECK (source_merchandise_tax >= 0),
    source_merchandise_gross DECIMAL(19, 2) NOT NULL CHECK (source_merchandise_gross >= 0),
    source_total DECIMAL(19, 2) NOT NULL CHECK (source_total >= 0),
    merchandise_net DECIMAL(19, 2) NOT NULL CHECK (merchandise_net >= 0),
    merchandise_tax DECIMAL(19, 2) NOT NULL CHECK (merchandise_tax >= 0),
    merchandise_gross DECIMAL(19, 2) NOT NULL CHECK (merchandise_gross >= 0),
    total DECIMAL(19, 2) NOT NULL CHECK (total >= 0),
    PRIMARY KEY (entity_id, order_id),
    CONSTRAINT sales_checkout_source_identity_uq UNIQUE (entity_id, source_checkout_id),
    CONSTRAINT sales_checkout_source_order_fk FOREIGN KEY (entity_id, order_id)
        REFERENCES sales_order(entity_id, id),
    CONSTRAINT sales_checkout_source_currency_ck CHECK (currency = functional_currency),
    CONSTRAINT sales_checkout_source_fx_ck CHECK (
        (source_currency = currency AND fx_rate = 1 AND fx_as_of IS NULL)
        OR (source_currency <> currency AND fx_as_of IS NOT NULL AND fx_as_of <= priced_on)
    )
);

CREATE TABLE sales_order_checkout_source_line (
    entity_id BIGINT NOT NULL,
    order_id BIGINT NOT NULL,
    line_number INTEGER NOT NULL CHECK (line_number > 0),
    sku_id BIGINT NOT NULL CHECK (sku_id > 0),
    sku_code VARCHAR(60) NOT NULL,
    description VARCHAR(160) NOT NULL,
    unit_code VARCHAR(20) NOT NULL,
    quantity DECIMAL(19, 6) NOT NULL CHECK (quantity > 0),
    source_base_unit_price DECIMAL(19, 2) NOT NULL CHECK (source_base_unit_price >= 0),
    source_effective_unit_price DECIMAL(19, 2) NOT NULL CHECK (source_effective_unit_price >= 0),
    source_subtotal DECIMAL(19, 2) NOT NULL CHECK (source_subtotal >= 0),
    source_promotion_discount DECIMAL(19, 2) NOT NULL CHECK (source_promotion_discount >= 0),
    source_coupon_discount DECIMAL(19, 2) NOT NULL CHECK (source_coupon_discount >= 0),
    source_discount DECIMAL(19, 2) NOT NULL CHECK (source_discount >= 0),
    source_net_amount DECIMAL(19, 2) NOT NULL CHECK (source_net_amount >= 0),
    source_tax_amount DECIMAL(19, 2) NOT NULL CHECK (source_tax_amount >= 0),
    source_gross_amount DECIMAL(19, 2) NOT NULL CHECK (source_gross_amount >= 0),
    target_base_unit_price DECIMAL(19, 2) NOT NULL CHECK (target_base_unit_price >= 0),
    target_effective_unit_price DECIMAL(19, 2) NOT NULL CHECK (target_effective_unit_price >= 0),
    target_subtotal DECIMAL(19, 2) NOT NULL CHECK (target_subtotal >= 0),
    target_discount DECIMAL(19, 2) NOT NULL CHECK (target_discount >= 0),
    tax_category VARCHAR(30) NOT NULL,
    tax_rule_id BIGINT NOT NULL CHECK (tax_rule_id > 0),
    tax_rate DECIMAL(9, 4) NOT NULL CHECK (tax_rate >= 0),
    tax_inclusive BOOLEAN NOT NULL,
    promotion_code VARCHAR(40) NOT NULL,
    coupon_code VARCHAR(40) NOT NULL,
    PRIMARY KEY (entity_id, order_id, line_number),
    CONSTRAINT sales_checkout_source_line_order_fk FOREIGN KEY (entity_id, order_id, line_number)
        REFERENCES sales_order_line(entity_id, order_id, line_number)
);