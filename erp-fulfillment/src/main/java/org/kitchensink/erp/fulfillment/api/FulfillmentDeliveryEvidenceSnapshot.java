// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.api;

import java.time.Instant;

/** Immutable cursor metadata for paging persisted delivered-shipment evidence.
 *
 * @param entityId owning legal entity
 * @param asOf inclusive recorded and carrier-event time cutoff
 * @param trackingEventHighWatermark highest event ID visible when this snapshot opened
 * @param snapshotToken opaque cursor binding the entity, cutoff and event high-water mark
 */
public record FulfillmentDeliveryEvidenceSnapshot(long entityId, Instant asOf,
                                                  long trackingEventHighWatermark,
                                                  String snapshotToken) {}