-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.

ALTER TABLE receivables_payment
    ADD COLUMN refunded_amount DECIMAL(19, 2) NOT NULL DEFAULT 0 CHECK (refunded_amount >= 0);

ALTER TABLE receivables_payment DROP CONSTRAINT receivables_payment_amounts_ck;
ALTER TABLE receivables_payment ADD CONSTRAINT receivables_payment_amounts_ck CHECK (
    allocated_amount + remaining_amount + refunded_amount = amount
);
ALTER TABLE receivables_payment ADD CONSTRAINT receivables_payment_refund_state_ck CHECK (
    (status = 'REFUNDED' AND allocated_amount = 0 AND remaining_amount = 0 AND refunded_amount = amount)
    OR (status <> 'REFUNDED' AND refunded_amount < amount)
);