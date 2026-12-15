// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/** Persisted installed-equipment snapshot and its append-only history.
 *
 * @param id stable Service asset identifier
 * @param snapshot immutable entity/customer/SKU/serial and warranty identity
 * @param customerReference CRM account reference at registration
 * @param customerName CRM account display name at registration
 * @param skuCode Catalog SKU code at registration
 * @param skuName Catalog SKU name at registration
 * @param sourceSalesOrderReference Sales order reference at registration
 * @param sourceShipmentReference Fulfillment shipment reference at registration
 * @param warrantyEvidenceReference cited source warranty document
 * @param registeredAt UTC registration timestamp
 * @param history immutable asset lifecycle events
 */
public record InstalledAsset(long id, InstalledAssetSnapshot snapshot, String customerReference,
                             String customerName, String skuCode, String skuName,
                             String sourceSalesOrderReference, String sourceShipmentReference,
                             String warrantyEvidenceReference, Instant registeredAt,
                             List<InstalledAssetHistoryEntry> history) {
    /** Copies history and validates the persisted asset's public snapshot. */
    public InstalledAsset {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(customerReference, "customerReference");
        Objects.requireNonNull(customerName, "customerName");
        Objects.requireNonNull(skuCode, "skuCode");
        Objects.requireNonNull(skuName, "skuName");
        Objects.requireNonNull(sourceSalesOrderReference, "sourceSalesOrderReference");
        Objects.requireNonNull(sourceShipmentReference, "sourceShipmentReference");
        Objects.requireNonNull(warrantyEvidenceReference, "warrantyEvidenceReference");
        Objects.requireNonNull(registeredAt, "registeredAt");
        Objects.requireNonNull(history, "history");
        history = List.copyOf(history);
        if (id < 1 || customerReference.isBlank() || customerName.isBlank() || skuCode.isBlank()
                || skuName.isBlank() || sourceSalesOrderReference.isBlank() || sourceShipmentReference.isBlank()
                || warrantyEvidenceReference.isBlank() || history.isEmpty()) {
            throw new IllegalArgumentException("Installed asset snapshot is incomplete");
        }
    }
}