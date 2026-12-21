-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.

ALTER TABLE procurement_receipt_line
    ADD COLUMN source_currency CHAR(3)
        CHECK (source_currency IS NULL OR source_currency IN ('EUR', 'USD', 'GBP'));
ALTER TABLE procurement_receipt_line
    ADD COLUMN source_unit_price DECIMAL(19, 4)
        CHECK (source_unit_price IS NULL OR source_unit_price >= 0);
ALTER TABLE procurement_receipt_line
    ADD COLUMN source_extension DECIMAL(19, 2)
        CHECK (source_extension IS NULL OR source_extension >= 0);
ALTER TABLE procurement_receipt_line
    ADD COLUMN valuation_status VARCHAR(12) NOT NULL DEFAULT 'UNAVAILABLE'
        CHECK (valuation_status IN ('AVAILABLE', 'HELD', 'UNAVAILABLE'));
ALTER TABLE procurement_receipt_line
    ADD CONSTRAINT ck_procurement_receipt_line_valuation_snapshot CHECK (
        (valuation_status = 'UNAVAILABLE' AND source_currency IS NULL
            AND source_unit_price IS NULL AND source_extension IS NULL)
        OR (valuation_status IN ('AVAILABLE', 'HELD') AND source_currency IS NOT NULL
            AND source_unit_price IS NOT NULL AND source_extension IS NOT NULL)
    );