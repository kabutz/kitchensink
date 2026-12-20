// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** One delivered shipment line linked to Sales, actual Inventory issue evidence and persisted proof.
 *
 * @param entityId owning legal entity
 * @param shipmentId Fulfillment shipment identifier
 * @param shipmentReference immutable shipment reference
 * @param shipmentStatus delivery state proven by the matching proof and tracking event
 * @param shipmentLineNumber immutable wave line number within the shipment
 * @param salesOrderId Sales order identifier resolved through Sales
 * @param salesOrderReference immutable Sales order reference
 * @param salesLineNumber Sales order line linked to the shipment line
 * @param customerAccountId immutable customer account identity from the Sales order snapshot
 * @param customerAccountName customer account name from the Sales order snapshot, not recipient text
 * @param inventoryMovementId original Inventory issue event identifier
 * @param inventoryMovementLineNumber original Inventory issue line
 * @param skuId Catalog SKU identity from the Inventory movement
 * @param skuCode immutable SKU code from the Inventory movement
 * @param productName product description from the Inventory movement snapshot
 * @param unitCode SKU base unit
 * @param batchCode canonical Inventory batch/lot code; serial tracking stores the serial here too
 * @param serialCode canonical serial, or null for nonserialized stock
 * @param quantity positive base-unit quantity physically issued
 * @param movementDate original Inventory business date
 * @param deliveryEventId persisted DELIVERED tracking-event identifier
 * @param deliveredAt carrier-reported delivery time from the matching proof/event
 * @param evidenceRecordedAt time Fulfillment persisted the tracking event
 * @param recipientName delivery recipient from persisted proof, not the customer account
 * @param proofReference local proof reference from the matching event and proof snapshot
 * @param deliveryDetail persisted tracking-event detail
 */
public record DeliveredShipmentEvidence(long entityId, long shipmentId, String shipmentReference,
                                         ShipmentStatus shipmentStatus, int shipmentLineNumber,
                                         long salesOrderId, String salesOrderReference, int salesLineNumber,
                                         long customerAccountId, String customerAccountName,
                                         long inventoryMovementId, int inventoryMovementLineNumber,
                                         long skuId, String skuCode, String productName, String unitCode,
                                         String batchCode, String serialCode, BigDecimal quantity,
                                         LocalDate movementDate, long deliveryEventId, Instant deliveredAt,
                                         Instant evidenceRecordedAt, String recipientName,
                                         String proofReference, String deliveryDetail) {}