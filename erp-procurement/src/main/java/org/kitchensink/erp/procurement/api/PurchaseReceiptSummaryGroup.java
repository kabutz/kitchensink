// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/** Aggregate for one supplier, purchase order, source currency and receipt valuation status.
 *
 * @param supplierId entity-owned supplier identity
 * @param supplierName purchase-order supplier-name snapshot
 * @param purchaseOrderId source purchase-order identity
 * @param purchaseOrderReference purchase-order reference snapshot
 * @param sourceCurrency snapshotted currency, null only for unavailable source evidence
 * @param valuationStatus availability of source-price evidence
 * @param receiptCount distinct receipts represented by this group
 * @param lineCount source lines represented by this group
 * @param sourceExtension summed source extension in sourceCurrency, null for unavailable evidence
 * @param supplierReturns return and reversal identities attached to in-range receipt lines; not netted from totals
 */
public record PurchaseReceiptSummaryGroup(long supplierId, String supplierName, long purchaseOrderId,
                                          String purchaseOrderReference, String sourceCurrency,
                                          PurchaseReceiptValuationStatus valuationStatus, long receiptCount,
                                          long lineCount, BigDecimal sourceExtension,
                                          List<SupplierReturnEvidence> supplierReturns) {
    /** Copies return identities defensively and checks currency/status and aggregate consistency. */
    public PurchaseReceiptSummaryGroup {
        Objects.requireNonNull(supplierName, "supplierName");
        Objects.requireNonNull(purchaseOrderReference, "purchaseOrderReference");
        Objects.requireNonNull(valuationStatus, "valuationStatus");
        Objects.requireNonNull(supplierReturns, "supplierReturns");
        supplierReturns = List.copyOf(supplierReturns);
        if (supplierId < 1 || supplierName.isBlank() || purchaseOrderId < 1 || purchaseOrderReference.isBlank()
                || receiptCount < 1 || lineCount < receiptCount) {
            throw new IllegalArgumentException("Purchase receipt summary group identity is invalid.");
        }
        if (valuationStatus == PurchaseReceiptValuationStatus.UNAVAILABLE) {
            if (sourceCurrency != null || sourceExtension != null) {
                throw new IllegalArgumentException("Unavailable source evidence cannot contain currency or amount.");
            }
        } else if (sourceCurrency == null || !sourceCurrency.matches("[A-Z]{3}")
                || sourceExtension == null || sourceExtension.signum() < 0 || sourceExtension.scale() > 2) {
            throw new IllegalArgumentException("Available or held source evidence requires currency and amount.");
        }
    }

    /** Immutable vendor-return and optional reversal identity for a receipt line in this group. */
    public record SupplierReturnEvidence(long supplierReturnId, String returnReference,
                                         long receiptId, String receiptReference, int receiptLineNumber,
                                         BigDecimal quantity, LocalDate returnedOn, String status,
                                         boolean financiallyPosted, Long reversalId,
                                         String reversalReference, LocalDate reversedOn) {
        /** Checks the original return identity and the all-or-none reversal identity. */
        public SupplierReturnEvidence {
            Objects.requireNonNull(returnReference, "returnReference");
            Objects.requireNonNull(receiptReference, "receiptReference");
            Objects.requireNonNull(quantity, "quantity");
            Objects.requireNonNull(returnedOn, "returnedOn");
            Objects.requireNonNull(status, "status");
            boolean reversed = reversalId != null;
            if (supplierReturnId < 1 || returnReference.isBlank() || receiptId < 1 || receiptReference.isBlank()
                    || receiptLineNumber < 1 || quantity.signum() <= 0 || quantity.scale() > 6
                    || (!status.equals("RECORDED") && !status.equals("REVERSED"))
                    || reversed != status.equals("REVERSED")
                    || (reversed && (reversalId < 1 || reversalReference == null
                    || reversalReference.isBlank() || reversedOn == null))
                    || (!reversed && (reversalReference != null || reversedOn != null))) {
                throw new IllegalArgumentException("Supplier-return summary identity is invalid.");
            }
        }
    }
}