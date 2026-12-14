-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
ALTER TABLE legal_entity ADD COLUMN page_size INTEGER DEFAULT 10 NOT NULL
    CHECK (page_size IN (5, 10, 20, 50));
