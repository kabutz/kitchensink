-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
CREATE TABLE number_series (
    entity_id BIGINT NOT NULL REFERENCES legal_entity(id),
    code VARCHAR(20) NOT NULL,
    prefix VARCHAR(20) NOT NULL,
    next_value BIGINT NOT NULL CHECK (next_value BETWEEN 1 AND 1000000000),
    PRIMARY KEY (entity_id, code)
);

CREATE TABLE number_allocation (
    entity_id BIGINT NOT NULL,
    series_code VARCHAR(20) NOT NULL,
    request_key VARCHAR(64) NOT NULL,
    sequence_value BIGINT NOT NULL,
    reference VARCHAR(30) NOT NULL,
    PRIMARY KEY (entity_id, series_code, request_key),
    UNIQUE (entity_id, series_code, sequence_value),
    FOREIGN KEY (entity_id, series_code) REFERENCES number_series(entity_id, code)
);
