-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.
ALTER TABLE service_ticket_event ADD COLUMN business_date DATE;
ALTER TABLE service_billable_work ADD COLUMN performed_on DATE;