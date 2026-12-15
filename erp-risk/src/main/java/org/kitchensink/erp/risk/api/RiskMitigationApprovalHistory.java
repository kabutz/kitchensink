// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.api;

import java.time.Instant;

/** Append-only approval request, decision or resubmission event for a mitigation. */
public record RiskMitigationApprovalHistory(long id, long mitigationId,
                                            RiskMitigationApprovalStatus fromStatus,
                                            RiskMitigationApprovalStatus toStatus, String note,
                                            String actorId, Instant occurredAt) {}