// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import java.time.Instant;

/** Immutable cursor metadata for paging one entity's committed Inventory movement history.
 *
 * @param entityId owning legal entity
 * @param asOf inclusive recorded-time cutoff; user-entered movement dates do not define the cutoff
 * @param movementHighWatermark highest entity movement ID visible when the snapshot was opened
 * @param snapshotToken opaque cursor binding the entity, cutoff and movement high-water mark
 */
public record InventoryTraceSnapshot(long entityId, Instant asOf, long movementHighWatermark,
                                     String snapshotToken) {}