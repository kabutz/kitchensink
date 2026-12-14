-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
ALTER TABLE workforce_payroll_run DROP CONSTRAINT uq_workforce_payroll_period;

ALTER TABLE workforce_payroll_run ADD COLUMN reopened_from_run_id BIGINT;
ALTER TABLE workforce_payroll_run ADD COLUMN cancelled_by VARCHAR(40);
ALTER TABLE workforce_payroll_run ADD COLUMN cancellation_reason VARCHAR(300);
ALTER TABLE workforce_payroll_run ADD COLUMN cancelled_at TIMESTAMP WITH TIME ZONE;

ALTER TABLE workforce_payroll_run ADD CONSTRAINT fk_workforce_payroll_reopened_from
    FOREIGN KEY (entity_id, reopened_from_run_id) REFERENCES workforce_payroll_run(entity_id, id);
ALTER TABLE workforce_payroll_run ADD CONSTRAINT ck_workforce_payroll_reopened_from
    CHECK (reopened_from_run_id IS NULL OR reopened_from_run_id <> id);
ALTER TABLE workforce_payroll_run ADD CONSTRAINT ck_workforce_payroll_cancellation
    CHECK (
        (cancelled_at IS NULL AND cancelled_by IS NULL AND cancellation_reason IS NULL)
        OR (cancelled_at IS NOT NULL AND cancelled_by IS NOT NULL AND cancellation_reason IS NOT NULL)
    );

CREATE TABLE workforce_payroll_period_lock (
    entity_id BIGINT NOT NULL REFERENCES legal_entity(id),
    period_starts_on DATE NOT NULL,
    period_ends_on DATE NOT NULL,
    active_run_id BIGINT,
    PRIMARY KEY (entity_id, period_starts_on, period_ends_on),
    CONSTRAINT fk_workforce_payroll_period_active_run FOREIGN KEY (entity_id, active_run_id)
        REFERENCES workforce_payroll_run(entity_id, id),
    CONSTRAINT ck_workforce_payroll_period_dates CHECK (period_ends_on >= period_starts_on)
);

INSERT INTO workforce_payroll_period_lock (entity_id, period_starts_on, period_ends_on, active_run_id)
SELECT entity_id, period_starts_on, period_ends_on, id
FROM workforce_payroll_run;