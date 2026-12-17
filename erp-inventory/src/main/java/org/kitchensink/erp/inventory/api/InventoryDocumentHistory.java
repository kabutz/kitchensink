// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import java.time.Instant;

/** Immutable status-history event for one entity-owned inventory document.
 *
 * @param entityId owning legal entity
 * @param documentType receipt, transfer or count category
 * @param documentId document identifier within the entity
 * @param revision one-based order among events for this document
 * @param fromStatus prior lifecycle state, or null for document creation
 * @param toStatus lifecycle state after the event
 * @param changedBy identifier of the local actor recording the event
 * @param changedAt event time represented as an instant
 * @param reason creation, transition or cancellation detail stored by Inventory
 */
public record InventoryDocumentHistory(long entityId, InventoryDocumentType documentType, long documentId,
                                       int revision, String fromStatus, String toStatus, String changedBy,
                                       Instant changedAt, String reason) {}