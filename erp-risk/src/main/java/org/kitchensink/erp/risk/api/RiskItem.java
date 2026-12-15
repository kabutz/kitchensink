// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.api;

import java.time.Instant;

/** Risk register item with inherent score components. */
public record RiskItem(long id, long entityId, String category, String title, String description,
                       RiskItemStatus status, int inherentLikelihood, int inherentImpact,
                       int inherentScore, Integer residualScore, String ownerPersona,
                       String rejectReason, String createdBy, Instant createdAt,
                       Instant updatedAt) {}
