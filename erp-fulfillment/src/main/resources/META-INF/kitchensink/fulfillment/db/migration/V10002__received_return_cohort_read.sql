-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
CREATE INDEX fulfillment_return_cohort_ix
    ON fulfillment_return_receipt(entity_id, received_at, id);
