// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.api;

import java.time.Instant;
import java.time.LocalDate;

/** Mitigation task on a risk item; completion requires an evidence note. */
public record RiskMitigation(long id, long entityId, long riskItemId, String title,
                             String description, String assignee, LocalDate dueOn,
                             String status, String evidenceNote, String createdBy,
                             Instant createdAt, Instant completedAt, String completedBy) {}
