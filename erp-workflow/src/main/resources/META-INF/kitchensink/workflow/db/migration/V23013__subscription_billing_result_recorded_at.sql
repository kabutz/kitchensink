-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
ALTER TABLE workflow_subscription_billing
    ADD COLUMN recorded_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP;

CREATE INDEX ix_workflow_subscription_billing_report
    ON workflow_subscription_billing(entity_id, invoice_date, preview_id);
