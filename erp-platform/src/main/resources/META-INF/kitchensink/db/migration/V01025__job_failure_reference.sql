-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
ALTER TABLE job_execution_failure ADD COLUMN failure_reference VARCHAR(36) UNIQUE;
