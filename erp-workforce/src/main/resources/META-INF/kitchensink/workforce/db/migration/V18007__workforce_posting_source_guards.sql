-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
ALTER TABLE workforce_payroll_run ADD COLUMN posted_journal_id BIGINT;
ALTER TABLE workforce_payroll_run ADD COLUMN posted_on DATE;
ALTER TABLE workforce_payroll_run ADD COLUMN reversal_journal_id BIGINT;
ALTER TABLE workforce_payroll_run ADD COLUMN reversed_on DATE;
ALTER TABLE workforce_payroll_run ADD COLUMN reversal_reason VARCHAR(240);
ALTER TABLE workforce_payroll_run ADD COLUMN replacement_for_run_id BIGINT;

ALTER TABLE workforce_payroll_run ADD CONSTRAINT ck_workforce_payroll_posted_pair CHECK (
    (posted_journal_id IS NULL AND posted_on IS NULL)
    OR (posted_journal_id IS NOT NULL AND posted_on IS NOT NULL)
);
ALTER TABLE workforce_payroll_run ADD CONSTRAINT ck_workforce_payroll_reversal_pair CHECK (
    (reversal_journal_id IS NULL AND reversed_on IS NULL AND reversal_reason IS NULL)
    OR (reversal_journal_id IS NOT NULL AND reversed_on IS NOT NULL AND reversal_reason IS NOT NULL)
);
ALTER TABLE workforce_payroll_run ADD CONSTRAINT ck_workforce_payroll_source_state CHECK (
    (status = 'DRAFT' AND posted_journal_id IS NULL AND reversal_journal_id IS NULL)
    OR (status = 'APPROVED' AND (reversal_journal_id IS NULL OR posted_journal_id IS NOT NULL))
);
ALTER TABLE workforce_payroll_run ADD CONSTRAINT ck_workforce_payroll_cancelled_source CHECK (
    cancelled_at IS NULL OR (posted_journal_id IS NULL AND reversal_journal_id IS NULL)
);
ALTER TABLE workforce_payroll_run ADD CONSTRAINT ck_workforce_payroll_replacement CHECK (
    replacement_for_run_id IS NULL
    OR (replacement_for_run_id <> id AND reopened_from_run_id IS NULL)
);
ALTER TABLE workforce_payroll_run ADD CONSTRAINT fk_workforce_payroll_replacement
    FOREIGN KEY (entity_id, replacement_for_run_id) REFERENCES workforce_payroll_run(entity_id, id);
ALTER TABLE workforce_payroll_run ADD CONSTRAINT uq_workforce_payroll_replacement
    UNIQUE (entity_id, replacement_for_run_id);
ALTER TABLE workforce_payroll_run ADD CONSTRAINT uq_workforce_payroll_posted_journal
    UNIQUE (entity_id, posted_journal_id);
ALTER TABLE workforce_payroll_run ADD CONSTRAINT uq_workforce_payroll_reversal_journal
    UNIQUE (entity_id, reversal_journal_id);

ALTER TABLE workforce_expense_reimbursement_run ADD COLUMN posted_journal_id BIGINT;
ALTER TABLE workforce_expense_reimbursement_run ADD COLUMN posted_on DATE;
ALTER TABLE workforce_expense_reimbursement_run ADD COLUMN reversal_journal_id BIGINT;
ALTER TABLE workforce_expense_reimbursement_run ADD COLUMN reversed_on DATE;
ALTER TABLE workforce_expense_reimbursement_run ADD COLUMN reversal_reason VARCHAR(240);

ALTER TABLE workforce_expense_reimbursement_run ADD CONSTRAINT ck_workforce_reimbursement_posted_pair CHECK (
    (posted_journal_id IS NULL AND posted_on IS NULL)
    OR (posted_journal_id IS NOT NULL AND posted_on IS NOT NULL)
);
ALTER TABLE workforce_expense_reimbursement_run ADD CONSTRAINT ck_workforce_reimbursement_reversal_pair CHECK (
    (reversal_journal_id IS NULL AND reversed_on IS NULL AND reversal_reason IS NULL)
    OR (reversal_journal_id IS NOT NULL AND reversed_on IS NOT NULL AND reversal_reason IS NOT NULL)
);
ALTER TABLE workforce_expense_reimbursement_run ADD CONSTRAINT ck_workforce_reimbursement_source_state CHECK (
    (status IN ('DRAFT_PREVIEW', 'CANCELLED_PREVIEW')
        AND posted_journal_id IS NULL AND reversal_journal_id IS NULL)
    OR (status = 'APPROVED_PREVIEW'
        AND (reversal_journal_id IS NULL OR posted_journal_id IS NOT NULL))
);
ALTER TABLE workforce_expense_reimbursement_run ADD CONSTRAINT uq_workforce_reimbursement_posted_journal
    UNIQUE (entity_id, posted_journal_id);
ALTER TABLE workforce_expense_reimbursement_run ADD CONSTRAINT uq_workforce_reimbursement_reversal_journal
    UNIQUE (entity_id, reversal_journal_id);

CREATE TABLE workforce_expense_reimbursement_claim_consumption (
    entity_id BIGINT NOT NULL,
    expense_claim_id BIGINT NOT NULL,
    reimbursement_run_id BIGINT NOT NULL,
    posted_journal_id BIGINT NOT NULL,
    posted_on DATE NOT NULL,
    reversal_journal_id BIGINT,
    reversed_on DATE,
    reversal_reason VARCHAR(240),
    PRIMARY KEY (entity_id, expense_claim_id),
    CONSTRAINT fk_workforce_reimbursement_consumption_line
        FOREIGN KEY (entity_id, reimbursement_run_id, expense_claim_id)
        REFERENCES workforce_expense_reimbursement_line(entity_id, reimbursement_run_id, expense_claim_id),
    CONSTRAINT ck_workforce_reimbursement_consumption_reversal CHECK (
        (reversal_journal_id IS NULL AND reversed_on IS NULL AND reversal_reason IS NULL)
        OR (reversal_journal_id IS NOT NULL AND reversed_on IS NOT NULL AND reversal_reason IS NOT NULL)
    )
);

CREATE INDEX ix_workforce_reimbursement_consumption_run
    ON workforce_expense_reimbursement_claim_consumption(entity_id, reimbursement_run_id);