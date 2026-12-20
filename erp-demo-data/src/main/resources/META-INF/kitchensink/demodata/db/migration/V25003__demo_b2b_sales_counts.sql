-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
-- Actual Sales/Receivables counts for the B2B history package (#828, REQ-0002-R7 to R10).
ALTER TABLE demo_load_part ADD sales_orders INTEGER NOT NULL DEFAULT 0;
ALTER TABLE demo_load_part ADD receivable_invoices INTEGER NOT NULL DEFAULT 0;
ALTER TABLE demo_load_part ADD receivable_payments INTEGER NOT NULL DEFAULT 0;

ALTER TABLE demo_seed_run ADD sales_orders INTEGER NOT NULL DEFAULT 0;
ALTER TABLE demo_seed_run ADD receivable_invoices INTEGER NOT NULL DEFAULT 0;
ALTER TABLE demo_seed_run ADD receivable_payments INTEGER NOT NULL DEFAULT 0;