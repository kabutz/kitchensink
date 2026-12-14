-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
CREATE TABLE demo_seed_control (id INTEGER PRIMARY KEY CHECK(id = 1));
INSERT INTO demo_seed_control(id) VALUES(1);
CREATE TABLE demo_seed_run (
 id INTEGER PRIMARY KEY CHECK(id = 1), seed_version VARCHAR(40) NOT NULL,
 profile VARCHAR(20) NOT NULL, reference_date DATE NOT NULL, fingerprint VARCHAR(64) NOT NULL,
 entities INTEGER NOT NULL, skus INTEGER NOT NULL, customers INTEGER NOT NULL,
 suppliers INTEGER NOT NULL, warehouses INTEGER NOT NULL, stores INTEGER NOT NULL,
 movements INTEGER NOT NULL, purchase_orders INTEGER NOT NULL
);
CREATE TABLE demo_seed_scenario (
 scenario_number INTEGER PRIMARY KEY, entity_id BIGINT NOT NULL,
 title VARCHAR(120) NOT NULL, expected_state VARCHAR(500) NOT NULL, path VARCHAR(240) NOT NULL
);
