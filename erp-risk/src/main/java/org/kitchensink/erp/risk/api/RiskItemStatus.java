// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.api;

/** Lifecycle for a risk register item. */
public enum RiskItemStatus {
    /** Editable draft before submission. */
    DRAFT,
    /** Submitted for approval. */
    SUBMITTED,
    /** Approved for active monitoring. */
    APPROVED,
    /** Explicitly accepted without further mitigation. */
    ACCEPTED,
    /** Mitigation tasks are in progress. */
    MITIGATING,
    /** Closed terminal state. */
    CLOSED,
    /** Rejected from SUBMITTED back toward DRAFT via reject path. */
    REJECTED
}
