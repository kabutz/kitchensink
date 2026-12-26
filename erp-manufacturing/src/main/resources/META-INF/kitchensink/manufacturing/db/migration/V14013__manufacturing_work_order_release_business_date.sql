-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
ALTER TABLE manufacturing_work_order_event ADD COLUMN release_business_date DATE;

ALTER TABLE manufacturing_work_order_event ADD CONSTRAINT ck_mfg_work_order_release_business_date CHECK
    (release_business_date IS NULL OR
        (event_number = 2 AND from_state = 'DRAFT' AND to_state = 'RELEASED'));