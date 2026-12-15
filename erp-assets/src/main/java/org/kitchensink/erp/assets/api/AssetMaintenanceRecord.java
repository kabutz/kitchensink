// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.api;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Maintenance event log referencing, but not duplicating, a Payables source document.
 * @param id stable entity-scoped maintenance identifier
 * @param entityId owning legal entity
 * @param assetId maintained asset
 * @param servicedOn maintenance service date
 * @param category fictional maintenance category
 * @param description safe maintenance description
 * @param sourceReference Payables source reference; no expense row is duplicated
 * @param idempotencyKey exact request replay key
 * @param createdAt log creation instant
 */
public record AssetMaintenanceRecord(long id, long entityId, long assetId, LocalDate servicedOn,
                                     String category, String description, String sourceReference,
                                     String idempotencyKey, Instant createdAt) {
}