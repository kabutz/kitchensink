// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.api;

import java.time.Instant;
import java.time.LocalDate;

/** Local activity linked to exactly one account, lead or opportunity. */
public record CrmActivity(long id, long entityId, Long accountId, Long leadId, Long opportunityId,
                          ActivityType type, String subject, String details, LocalDate dueDate,
                          LocalDate followUpDate, ActivityStatus status, String createdBy, Instant createdAt) {}
