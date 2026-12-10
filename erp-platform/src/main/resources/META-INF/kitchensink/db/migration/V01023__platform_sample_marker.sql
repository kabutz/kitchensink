-- AI-generated educational example. Not production software.
CREATE TABLE platform_sample_marker (
    id INTEGER PRIMARY KEY CHECK (id = 1),
    entity_id BIGINT NOT NULL UNIQUE REFERENCES legal_entity(id)
);
