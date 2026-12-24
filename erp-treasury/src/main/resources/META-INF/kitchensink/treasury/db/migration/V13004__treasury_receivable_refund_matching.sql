-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.

ALTER TABLE treasury_match_link DROP CONSTRAINT CONSTRAINT_78A;

ALTER TABLE treasury_match_link ADD CONSTRAINT treasury_match_link_target_type_ck
    CHECK (target_type IN (
        'RECEIVABLE_PAYMENT', 'RECEIVABLE_REFUND', 'PAYABLE_PAYMENT', 'TRANSFER_OUT', 'TRANSFER_IN', 'BANK_CHARGE'));