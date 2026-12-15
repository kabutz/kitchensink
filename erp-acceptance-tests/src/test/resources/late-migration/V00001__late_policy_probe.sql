-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
CREATE TABLE late_policy_probe (
    id INTEGER NOT NULL,
    marker VARCHAR(32) NOT NULL,
    CONSTRAINT pk_late_policy_probe PRIMARY KEY (id),
    CONSTRAINT ck_late_policy_probe_id CHECK (id > 0),
    CONSTRAINT uq_late_policy_probe_marker UNIQUE (marker)
);

CREATE INDEX ix_late_policy_probe_marker ON late_policy_probe (marker);