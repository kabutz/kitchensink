// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.api;

import java.time.Instant;
import java.time.LocalDate;

/** Operational incident optionally linked to a risk item. */
public record RiskIncident(long id, long entityId, Long riskItemId, String title,
                           String description, int severity, LocalDate occurredOn,
                           String status, String createdBy, Instant createdAt,
                           Instant closedAt) {}
