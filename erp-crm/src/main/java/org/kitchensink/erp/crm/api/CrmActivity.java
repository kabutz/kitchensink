// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.api;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Local activity linked to exactly one account, lead or opportunity.
 *
 * @param id generated identifier for this activity
 * @param entityId identifier of the legal entity that owns the activity
 * @param accountId linked account identifier, or {@code null} when linked to a lead or opportunity
 * @param leadId linked lead identifier, or {@code null} when linked to an account or opportunity
 * @param opportunityId linked opportunity identifier, or {@code null} when linked to an account or lead
 * @param type local activity category; recording it does not send a communication
 * @param subject required short summary of the activity
 * @param details optional descriptive text, represented by an empty string when omitted
 * @param dueDate optional date by which the activity is due, or {@code null} when none is set
 * @param followUpDate optional date for the next follow-up, or {@code null} when none is set
 * @param status current open, completed, or cancelled state
 * @param createdBy identifier of the local persona that recorded the activity
 * @param createdAt instant when the activity was recorded
 */
public record CrmActivity(long id, long entityId, Long accountId, Long leadId, Long opportunityId,
                          ActivityType type, String subject, String details, LocalDate dueDate,
                          LocalDate followUpDate, ActivityStatus status, String createdBy, Instant createdAt) {}
