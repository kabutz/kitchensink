-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.

ALTER TABLE assets_ledger_posting_evidence ADD COLUMN cost_amount DECIMAL(19, 2);
ALTER TABLE assets_ledger_posting_evidence ADD COLUMN accumulated_depreciation DECIMAL(19, 2);
ALTER TABLE assets_ledger_posting_evidence ADD COLUMN accumulated_impairment DECIMAL(19, 2);
ALTER TABLE assets_ledger_posting_evidence ADD COLUMN proceeds DECIMAL(19, 2);
ALTER TABLE assets_ledger_posting_evidence ADD COLUMN gain DECIMAL(19, 2);
ALTER TABLE assets_ledger_posting_evidence ADD COLUMN loss DECIMAL(19, 2);
ALTER TABLE assets_ledger_posting_evidence ADD COLUMN proceeds_receivable_id BIGINT;

EXECUTE IMMEDIATE 'ALTER TABLE assets_ledger_posting_evidence DROP CONSTRAINT '
    || QUOTE_IDENT((
        SELECT cc.constraint_name
        FROM information_schema.table_constraints tc
        JOIN information_schema.check_constraints cc
            ON cc.constraint_catalog = tc.constraint_catalog
            AND cc.constraint_schema = tc.constraint_schema
            AND cc.constraint_name = tc.constraint_name
        WHERE tc.table_schema = 'PUBLIC'
            AND tc.table_name = 'ASSETS_LEDGER_POSTING_EVIDENCE'
            AND tc.constraint_type = 'CHECK'
            AND cc.check_clause LIKE '%EVENT_AMOUNT%'
    ));

ALTER TABLE assets_ledger_posting_evidence DROP CONSTRAINT ck_assets_ledger_event_type;
ALTER TABLE assets_ledger_posting_evidence DROP CONSTRAINT ck_assets_ledger_reversal_fields;

ALTER TABLE assets_ledger_posting_evidence ADD CONSTRAINT ck_assets_ledger_event_type
    CHECK (event_type IN
        ('CAPITALIZATION', 'DEPRECIATION', 'IMPAIRMENT', 'DISPOSAL', 'CAPITALIZATION_REVERSAL'));

ALTER TABLE assets_ledger_posting_evidence ADD CONSTRAINT ck_assets_ledger_reversal_fields CHECK (
    (event_type IN ('CAPITALIZATION', 'DEPRECIATION', 'IMPAIRMENT', 'DISPOSAL')
        AND reverses_evidence_id IS NULL AND reversed_journal_id IS NULL
        AND reversal_reference IS NULL AND reversal_reason IS NULL)
    OR (event_type = 'CAPITALIZATION_REVERSAL' AND reverses_evidence_id IS NOT NULL
        AND reversed_journal_id IS NOT NULL AND reversal_reference IS NOT NULL
        AND reversal_reason IS NOT NULL)
);

ALTER TABLE assets_ledger_posting_evidence ADD CONSTRAINT ck_assets_ledger_event_amount CHECK (
    (event_type = 'DISPOSAL' AND event_amount >= 0)
    OR (event_type <> 'DISPOSAL' AND event_amount > 0)
);

ALTER TABLE assets_ledger_posting_evidence ADD CONSTRAINT ck_assets_ledger_disposal_facts CHECK (
    (event_type = 'DISPOSAL'
        AND cost_amount IS NOT NULL
        AND cost_amount > 0
        AND accumulated_depreciation IS NOT NULL
        AND accumulated_depreciation >= 0
        AND accumulated_impairment IS NOT NULL
        AND accumulated_impairment >= 0
        AND proceeds IS NOT NULL
        AND proceeds >= 0
        AND gain IS NOT NULL
        AND gain >= 0
        AND loss IS NOT NULL
        AND loss >= 0
        AND event_amount = cost_amount - accumulated_depreciation - accumulated_impairment
        AND gain = CASE WHEN proceeds > event_amount THEN proceeds - event_amount ELSE 0 END
        AND loss = CASE WHEN event_amount > proceeds THEN event_amount - proceeds ELSE 0 END
        AND ((proceeds > 0 AND proceeds_receivable_id IS NOT NULL AND proceeds_receivable_id > 0)
            OR (proceeds = 0 AND proceeds_receivable_id IS NULL)))
    OR (event_type <> 'DISPOSAL'
        AND cost_amount IS NULL
        AND accumulated_depreciation IS NULL
        AND accumulated_impairment IS NULL
        AND proceeds IS NULL
        AND gain IS NULL
        AND loss IS NULL
        AND proceeds_receivable_id IS NULL)
);

ALTER TABLE assets_ledger_posting_evidence ADD CONSTRAINT ck_assets_ledger_receivable_id
    CHECK (proceeds_receivable_id IS NULL OR proceeds_receivable_id > 0);

ALTER TABLE assets_ledger_posting_evidence ADD CONSTRAINT uq_assets_ledger_receivable
    UNIQUE (entity_id, proceeds_receivable_id);