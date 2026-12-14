// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.api;

import java.time.Instant;

/** Append-only risk item lifecycle event. */
public record RiskItemHistory(long id, long riskItemId, RiskItemStatus fromStatus,
                              RiskItemStatus toStatus, String note, String actorId,
                              Instant occurredAt) {}
