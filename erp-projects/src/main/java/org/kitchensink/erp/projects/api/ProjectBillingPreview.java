// AI-generated educational example. Not production software.
package org.kitchensink.erp.projects.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Immutable accepted-milestone eligibility snapshot; no receivable or journal is posted.
 * @param id stable Projects-owned identifier
 * @param entityId owning legal entity
 * @param projectId owning project
 * @param milestoneId accepted source milestone
 * @param projectReference project reference snapshot
 * @param customerAccountId source CRM account identifier
 * @param customerReference customer reference snapshot
 * @param milestoneReference milestone reference snapshot
 * @param milestoneName milestone name snapshot
 * @param acceptedBy milestone approver reference
 * @param amount accepted fixed amount snapshot
 * @param currency functional currency snapshot
 * @param acceptedOn acceptance date snapshot
 * @param status always {@link ProjectBillingPreviewStatus#PREVIEW}
 * @param idempotencyKey replay key
 * @param createdAt preview creation instant
 */
public record ProjectBillingPreview(long id, long entityId, long projectId, long milestoneId,
                                    String projectReference, long customerAccountId, String customerReference,
                                    String milestoneReference, String milestoneName, String acceptedBy,
                                    BigDecimal amount, String currency, LocalDate acceptedOn,
                                    ProjectBillingPreviewStatus status, String idempotencyKey, Instant createdAt) {
}