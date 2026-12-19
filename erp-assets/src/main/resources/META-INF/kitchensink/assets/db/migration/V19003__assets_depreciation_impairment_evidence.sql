-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.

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
            AND cc.check_clause LIKE '%EVENT_TYPE%'
            AND cc.check_clause LIKE '%CAPITALIZATION_REVERSAL%'
            AND cc.check_clause NOT LIKE '%REVERSAL_REASON%'
    ));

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
            AND cc.check_clause LIKE '%REVERSAL_REASON%'
    ));

ALTER TABLE assets_ledger_posting_evidence ADD CONSTRAINT ck_assets_ledger_event_type
    CHECK (event_type IN ('CAPITALIZATION', 'DEPRECIATION', 'IMPAIRMENT', 'CAPITALIZATION_REVERSAL'));

ALTER TABLE assets_ledger_posting_evidence ADD CONSTRAINT ck_assets_ledger_reversal_fields CHECK (
    (event_type IN ('CAPITALIZATION', 'DEPRECIATION', 'IMPAIRMENT')
        AND reverses_evidence_id IS NULL AND reversed_journal_id IS NULL
        AND reversal_reference IS NULL AND reversal_reason IS NULL)
    OR (event_type = 'CAPITALIZATION_REVERSAL' AND reverses_evidence_id IS NOT NULL
        AND reversed_journal_id IS NOT NULL AND reversal_reference IS NOT NULL
        AND reversal_reason IS NOT NULL)
);