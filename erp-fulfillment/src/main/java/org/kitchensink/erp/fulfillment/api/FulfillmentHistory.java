// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.api;

import java.time.Instant;

/** Append-only fulfillment document status event. */
public record FulfillmentHistory(String documentType, long documentId, String fromStatus,
                                 String toStatus, String detail, String actorId, Instant occurredAt) {}
