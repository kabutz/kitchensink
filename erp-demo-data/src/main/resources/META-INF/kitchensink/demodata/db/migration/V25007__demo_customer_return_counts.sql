-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
ALTER TABLE demo_load_part ADD sales_returns INTEGER NOT NULL DEFAULT 0;
ALTER TABLE demo_load_part ADD fulfillment_returns INTEGER NOT NULL DEFAULT 0;
ALTER TABLE demo_load_part ADD customer_return_dispositions INTEGER NOT NULL DEFAULT 0;
ALTER TABLE demo_load_part ADD receivable_credits INTEGER NOT NULL DEFAULT 0;
ALTER TABLE demo_load_part ADD receivable_refunds INTEGER NOT NULL DEFAULT 0;
ALTER TABLE demo_seed_run ADD sales_returns INTEGER NOT NULL DEFAULT 0;
ALTER TABLE demo_seed_run ADD fulfillment_returns INTEGER NOT NULL DEFAULT 0;
ALTER TABLE demo_seed_run ADD customer_return_dispositions INTEGER NOT NULL DEFAULT 0;
ALTER TABLE demo_seed_run ADD receivable_credits INTEGER NOT NULL DEFAULT 0;
ALTER TABLE demo_seed_run ADD receivable_refunds INTEGER NOT NULL DEFAULT 0;