-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.

ALTER TABLE sales_order_commitment_line
    ADD COLUMN base_quantity DECIMAL(19, 6);
ALTER TABLE sales_order_commitment_line
    ADD COLUMN base_unit_code VARCHAR(20);
ALTER TABLE sales_order_commitment_line
    ADD CONSTRAINT sales_commitment_line_base_pair_ck CHECK (
        (base_quantity IS NULL AND base_unit_code IS NULL)
        OR (base_quantity IS NOT NULL AND base_quantity >= 0 AND base_unit_code IS NOT NULL)
    );

ALTER TABLE sales_order_customer_cancellation_line
    ADD COLUMN base_quantity DECIMAL(19, 6);
ALTER TABLE sales_order_customer_cancellation_line
    ADD COLUMN base_unit_code VARCHAR(20);
ALTER TABLE sales_order_customer_cancellation_line
    ADD CONSTRAINT sales_customer_cancellation_base_pair_ck CHECK (
        (base_quantity IS NULL AND base_unit_code IS NULL)
        OR (base_quantity IS NOT NULL AND base_quantity >= 0 AND base_unit_code IS NOT NULL)
    );