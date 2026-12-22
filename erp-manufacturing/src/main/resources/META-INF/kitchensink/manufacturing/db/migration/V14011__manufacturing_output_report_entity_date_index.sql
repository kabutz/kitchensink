-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
CREATE INDEX ix_mfg_output_report_entity_date
    ON manufacturing_output_report (entity_id, business_date, id);