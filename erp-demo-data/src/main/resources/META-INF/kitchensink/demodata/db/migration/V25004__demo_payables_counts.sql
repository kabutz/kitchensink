-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
-- Persist actual purchase-order supplier invoice and payment counts for REQ-0002-R5.
ALTER TABLE demo_load_part ADD payable_invoices INTEGER NOT NULL DEFAULT 0;
ALTER TABLE demo_load_part ADD payable_payments INTEGER NOT NULL DEFAULT 0;

ALTER TABLE demo_seed_run ADD payable_invoices INTEGER NOT NULL DEFAULT 0;
ALTER TABLE demo_seed_run ADD payable_payments INTEGER NOT NULL DEFAULT 0;