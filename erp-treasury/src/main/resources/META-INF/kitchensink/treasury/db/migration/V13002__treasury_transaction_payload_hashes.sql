-- AI-generated educational example. Not production software.

ALTER TABLE treasury_bank_charge ADD COLUMN payload_hash CHAR(64);
ALTER TABLE treasury_transfer ADD COLUMN payload_hash CHAR(64);
ALTER TABLE treasury_payment_batch ADD COLUMN payload_hash CHAR(64);