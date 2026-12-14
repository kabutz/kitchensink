-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
-- Nullable legacy values mean unknown; never infer historical input availability.
ALTER TABLE risk_scenario_snapshot ADD COLUMN base_missing_input BOOLEAN;
ALTER TABLE risk_scenario_snapshot ADD COLUMN base_missing_input_note CLOB;
ALTER TABLE risk_scenario_snapshot ADD COLUMN stressed_missing_input BOOLEAN;
ALTER TABLE risk_scenario_snapshot ADD COLUMN stressed_missing_input_note CLOB;
