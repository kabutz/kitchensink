-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.

CREATE INDEX sales_order_amendment_event_date_ix
    ON sales_order_amendment(entity_id, cohort_event_at, cohort_watermark, id);

CREATE INDEX sales_order_commitment_cancellation_date_ix
    ON sales_order_commitment_event(entity_id, event_type, recorded_at, cohort_watermark, id);

CREATE INDEX sales_order_cancellation_event_date_ix
    ON sales_order_cancellation_event(entity_id, occurred_at, cohort_watermark, id);