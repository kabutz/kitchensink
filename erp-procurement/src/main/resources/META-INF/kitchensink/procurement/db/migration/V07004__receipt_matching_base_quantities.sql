-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.

ALTER TABLE procurement_receipt_line
    ADD COLUMN base_quantity DECIMAL(19, 6);
ALTER TABLE procurement_receipt_line
    ADD CONSTRAINT ck_procurement_receipt_line_base_quantity
        CHECK (base_quantity IS NULL OR base_quantity > 0);