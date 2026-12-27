-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
ALTER TABLE demo_load_part ADD IF NOT EXISTS production_orders INTEGER NOT NULL DEFAULT 0;
ALTER TABLE demo_seed_run ADD IF NOT EXISTS production_orders INTEGER NOT NULL DEFAULT 0;