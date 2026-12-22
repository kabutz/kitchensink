-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
ALTER TABLE demo_load_part ADD subscriptions INTEGER NOT NULL DEFAULT 0;
ALTER TABLE demo_load_part ADD subscription_invoices INTEGER NOT NULL DEFAULT 0;
ALTER TABLE demo_load_part ADD subscription_payments INTEGER NOT NULL DEFAULT 0;
ALTER TABLE demo_seed_run ADD subscriptions INTEGER NOT NULL DEFAULT 0;
ALTER TABLE demo_seed_run ADD subscription_invoices INTEGER NOT NULL DEFAULT 0;
ALTER TABLE demo_seed_run ADD subscription_payments INTEGER NOT NULL DEFAULT 0;