// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.projects.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** Immutable accepted-milestone billing eligibility snapshot; no receivable or journal is posted. */
public record ProjectBillingPreview(long id, long entityId, long projectId, long milestoneId,
                                    String projectReference, long customerAccountId, String customerReference,
                                    String milestoneReference, String milestoneName, String acceptedBy,
                                    BigDecimal amount, String currency, LocalDate acceptedOn,
                                    ProjectBillingPreviewStatus status, String idempotencyKey, Instant createdAt) {
}
