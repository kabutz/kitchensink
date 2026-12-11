// AI-generated educational example. Not production software.
package org.kitchensink.erp.projects.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Entity-owned milestone with a fixed contract amount in the project's functional currency.
 * @param id stable Projects-owned identifier
 * @param entityId owning legal entity
 * @param projectId owning project
 * @param reference entity-unique milestone reference
 * @param name display name
 * @param dueOn inclusive due date within project dates
 * @param billingAmount fixed, nonnegative exact two-decimal contract amount
 * @param currency entity functional currency
 * @param status planned or accepted state
 * @param acceptedOn effective acceptance date, null until accepted
 * @param acceptanceNote recorded acceptance rationale, null until accepted
 * @param acceptedBy administrator identifier, null until accepted
 * @param acceptanceIdempotencyKey stable acceptance replay key, null until accepted
 * @param createdAt creation instant
 */
public record ProjectMilestone(long id, long entityId, long projectId, String reference, String name,
                               LocalDate dueOn, BigDecimal billingAmount, String currency,
                               ProjectMilestoneStatus status, LocalDate acceptedOn, String acceptanceNote,
                               String acceptedBy, String acceptanceIdempotencyKey, Instant createdAt) {
}