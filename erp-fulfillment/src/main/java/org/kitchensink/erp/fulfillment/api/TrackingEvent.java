// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.api;

import java.time.Instant;

/** Idempotent simulated carrier milestone and optional proof snapshot. */
public record TrackingEvent(long id, String carrierEventId, TrackingEventType type,
                            Instant occurredAt, String detail, String recipientName,
                            String proofReference) {}
