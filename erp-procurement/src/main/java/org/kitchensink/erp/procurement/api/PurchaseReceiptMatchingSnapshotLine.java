// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.api;

import java.math.BigDecimal;
import java.util.Objects;

/** Immutable receipt and purchase-order line identity with source-price and Catalog base-quantity evidence.
 *
 * @param lineNumber one-based receipt line number
 * @param orderLineNumber one-based source purchase-order line number
 * @param skuId entity-owned Catalog SKU identifier
 * @param skuCode SKU code snapshotted when the purchase order was created
 * @param quantity source quantity in the purchase-order line unit
 * @param unitCode source purchase-order line unit
 * @param baseQuantity quantity converted to the SKU Catalog base unit at receipt time; null for legacy rows
 * @param sourceUnitPrice immutable purchase-order unit price, null for unavailable legacy evidence
 * @param sourceExtension source quantity times source unit price, rounded to cents HALF_UP, null if unavailable
 * @param currency source purchase-order currency, null if unavailable
 * @param valuationStatus availability of the source amount for same-currency matching
 * @param lotCode received lot snapshot or empty string
 * @param supplierSerial received supplier serial snapshot or empty string
 */
public record PurchaseReceiptMatchingSnapshotLine(int lineNumber, int orderLineNumber, long skuId,
                                                   String skuCode, BigDecimal quantity, String unitCode,
                                                   BigDecimal baseQuantity,
                                                   BigDecimal sourceUnitPrice, BigDecimal sourceExtension,
                                                   String currency, PurchaseReceiptValuationStatus valuationStatus,
                                                   String lotCode, String supplierSerial) {
    /** Validates source identity and ensures unavailable lines do not expose invented amounts. */
    public PurchaseReceiptMatchingSnapshotLine {
        Objects.requireNonNull(skuCode, "skuCode");
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(unitCode, "unitCode");
        Objects.requireNonNull(valuationStatus, "valuationStatus");
        Objects.requireNonNull(lotCode, "lotCode");
        Objects.requireNonNull(supplierSerial, "supplierSerial");
        if (lineNumber < 1 || orderLineNumber < 1 || skuId < 1 || skuCode.isBlank()
                || quantity.signum() <= 0 || quantity.scale() > 6 || unitCode.isBlank()
                || lotCode.length() > 60 || supplierSerial.length() > 60) {
            throw new IllegalArgumentException("Receipt matching line identity is invalid.");
        }
        if (baseQuantity != null && (baseQuantity.signum() <= 0 || baseQuantity.scale() > 6)) {
            throw new IllegalArgumentException("Receipt base quantity must be positive with at most six decimals.");
        }
        if (valuationStatus == PurchaseReceiptValuationStatus.UNAVAILABLE) {
            if (sourceUnitPrice != null || sourceExtension != null || currency != null) {
                throw new IllegalArgumentException("Unavailable receipt evidence cannot contain inferred amounts.");
            }
        } else if (sourceUnitPrice == null || sourceUnitPrice.signum() < 0 || sourceUnitPrice.scale() > 4
                || sourceExtension == null || sourceExtension.signum() < 0 || sourceExtension.scale() > 2
                || currency == null || !currency.matches("[A-Z]{3}")) {
            throw new IllegalArgumentException("Available or held receipt evidence requires source amounts and currency.");
        }
    }
}