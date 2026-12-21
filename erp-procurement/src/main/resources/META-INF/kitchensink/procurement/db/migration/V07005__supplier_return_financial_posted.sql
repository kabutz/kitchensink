-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
ALTER TABLE procurement_supplier_return
    ADD COLUMN financially_posted BOOLEAN NOT NULL DEFAULT FALSE;