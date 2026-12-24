-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.

CREATE INDEX receivables_allocated_refund_match_ix
    ON receivables_allocated_payment_refund(entity_id, currency, refund_date, id);