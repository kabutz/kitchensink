// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.api;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Immutable physical source for reconciliation through Inventory's public movement snapshots.
 * Posting-source identity is entity/movement/line; source issue identity is genealogy only.
 * No journal or financial-posting eligibility is implied.
 *
 * @param entityId owning legal entity
 * @param shipmentId original shipment
 * @param returnId return receipt, or null for an original shipment issue
 * @param salesLineNumber immutable Sales order line within the shipment's order
 * @param inventoryMovementId physical event identifier, including compensating return events
 * @param inventoryMovementLineNumber physical event line and posting-source component
 * @param sourceIssueMovementId original issue event; same event for shipment effects
 * @param sourceIssueMovementLineNumber original issue line for lot/serial genealogy
 * @param skuId original Catalog SKU identity
 * @param sku immutable movement SKU code
 * @param unitCode SKU base unit, never parcel or selling-unit conversion
 * @param batchCode original Inventory batch/lot code
 * @param serialCode original serial identity, or null for nonserialized stock
 * @param quantity positive issued or physically returned quantity, including scrapped goods
 * @param stockQuantityChange signed on-hand change; zero for quarantine scrap
 * @param stockValueChange signed Inventory extended value in currency; restock is the cumulative-cent delta
 *                         per original issue line, while scrap is zero physical value; no new rounding
 * @param currency immutable entity functional ISO currency, not a carrier quote conversion
 * @param movementDate original physical business date
 * @param binId source bin for issue, disposition target for returns (no on-hand addition for scrap)
 * @param type physical effect category
 */
public record FulfillmentStockEffect(long entityId, long shipmentId, Long returnId, int salesLineNumber,
                                     long inventoryMovementId, int inventoryMovementLineNumber,
                                     long sourceIssueMovementId, int sourceIssueMovementLineNumber,
                                     long skuId, String sku, String unitCode, String batchCode, String serialCode, BigDecimal quantity,
                                     BigDecimal stockQuantityChange, BigDecimal stockValueChange,
                                     String currency, LocalDate movementDate, long binId, StockEffectType type) {}
