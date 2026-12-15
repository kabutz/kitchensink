// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.api;

/** Current approval state of one mitigation; its existing task status remains on {@link RiskMitigation}. */
public record RiskMitigationApproval(long mitigationId, RiskMitigationApprovalStatus status) {}