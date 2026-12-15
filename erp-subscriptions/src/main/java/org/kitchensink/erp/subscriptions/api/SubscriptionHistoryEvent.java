// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.subscriptions.api;

import java.time.Instant;

/** Immutable event in a contract's entity-scoped lifecycle timeline. */
public record SubscriptionHistoryEvent(long id, String eventType, String description,
                                       String actorId, Instant occurredAt) {
}
