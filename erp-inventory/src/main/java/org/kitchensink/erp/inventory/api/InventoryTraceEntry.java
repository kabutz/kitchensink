// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import java.time.LocalDate;

/**
 * One immutable physical line for an exact entity/SKU/batch identity, not a document total.
 * Quantity and cost are original recorded values; return disposition distinguishes scrap.
 *
 * @param entityId owning legal entity
 * @param movementId original physical event identifier
 * @param reference original event reference
 * @param sourceType owning Inventory workflow
 * @param sourceReference original document/retry reference
 * @param movementDate original business date
 * @param description original event description
 * @param currency immutable entity functional currency for line costs
 * @param expiresOn immutable batch expiry, or null
 * @param restockable original RETURN disposition, or null for other event types
 * @param sourceIssueMovementId original issue for a RETURN, otherwise null
 * @param sourceIssueMovementLineNumber original issue line for a RETURN, otherwise null
 * @param line the matching original movement line, including bins, units and costs
 */
public record InventoryTraceEntry(long entityId, long movementId, String reference, String sourceType,
                                   String sourceReference, LocalDate movementDate, String description,
                                   String currency, LocalDate expiresOn, Boolean restockable,
                                   Long sourceIssueMovementId, Integer sourceIssueMovementLineNumber,
                                   InventoryMovementLine line) {}
