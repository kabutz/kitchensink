// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.projects.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** Entity-owned milestone with a fixed contract amount in the project's functional currency. */
public record ProjectMilestone(long id, long entityId, long projectId, String reference, String name,
                               LocalDate dueOn, BigDecimal billingAmount, String currency,
                               ProjectMilestoneStatus status, LocalDate acceptedOn, String acceptanceNote,
                               String acceptedBy, String acceptanceIdempotencyKey, Instant createdAt) {
}
