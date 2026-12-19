-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
-- Persisted load state (#822, REQ-0002-R4): one row per load and one row per named part, so an interrupted or
-- failed load is never reported complete and can be continued without duplicates.
CREATE TABLE demo_load (
    id INTEGER PRIMARY KEY CHECK (id = 1),
    seed_version VARCHAR(40) NOT NULL,
    profile VARCHAR(20) NOT NULL,
    end_date DATE NOT NULL,
    state VARCHAR(20) NOT NULL CHECK (state IN ('IN_PROGRESS', 'FAILED', 'COMPLETE')),
    failure VARCHAR(500),
    started_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE demo_load_part (
    part_key VARCHAR(60) PRIMARY KEY,
    ordinal INTEGER NOT NULL UNIQUE,
    title VARCHAR(120) NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('PENDING', 'RUNNING', 'FAILED', 'COMPLETE')),
    entities INTEGER NOT NULL DEFAULT 0,
    skus INTEGER NOT NULL DEFAULT 0,
    customers INTEGER NOT NULL DEFAULT 0,
    suppliers INTEGER NOT NULL DEFAULT 0,
    warehouses INTEGER NOT NULL DEFAULT 0,
    stores INTEGER NOT NULL DEFAULT 0,
    movements INTEGER NOT NULL DEFAULT 0,
    purchase_orders INTEGER NOT NULL DEFAULT 0,
    items INTEGER NOT NULL DEFAULT 0,
    failure VARCHAR(500),
    completed_at TIMESTAMP WITH TIME ZONE
);
