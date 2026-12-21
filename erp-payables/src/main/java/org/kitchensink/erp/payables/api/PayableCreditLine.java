// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Immutable credit-note line against one supplier invoice line.
 *
 * @param lineNumber one-based credit-note line number
 * @param invoiceLineNumber source supplier-invoice line number
 * @param skuId source Catalog SKU when present
 * @param skuCode source SKU code snapshot when present
 * @param description credited line description
 * @param quantity credited invoice-unit quantity
 * @param unitPrice source invoice unit price
 * @param taxCategory source invoice tax category
 * @param taxRate source invoice tax rate
 * @param taxInclusive whether the source invoice amount includes tax
 * @param netAmount credit-line net amount
 * @param taxAmount credit-line tax amount
 * @param grossAmount credit-line gross amount
 * @param supplierReturnId linked Procurement supplier return, null for a generic credit
 * @param procurementReceiptId receipt identified by the supplier return
 * @param receiptLineNumber source line in the Procurement receipt
 * @param receiptAccrualJournalId linked receipt-accrual journal, null when a zero-valued receipt line has none
 * @param returnBaseQuantity linked return quantity in the SKU base unit
 * @param receiptSourceAccrualAmount exact source accrual amount reversed by this credit line
 */
public record PayableCreditLine(int lineNumber, int invoiceLineNumber, Long skuId, String skuCode,
                                String description, BigDecimal quantity, BigDecimal unitPrice,
                                String taxCategory, BigDecimal taxRate, boolean taxInclusive,
                                BigDecimal netAmount, BigDecimal taxAmount, BigDecimal grossAmount,
                                Long supplierReturnId, Long procurementReceiptId, Integer receiptLineNumber,
                                Long receiptAccrualJournalId, BigDecimal returnBaseQuantity,
                                BigDecimal receiptSourceAccrualAmount) {
    /**
     * Validates optional return/allocation evidence and retains its supported precision.
     *
     * @throws IllegalArgumentException if linked evidence is partial, invalid, or exceeds supported precision
     */
    public PayableCreditLine {
        boolean returnLinked = supplierReturnId != null;
        boolean allocationEvidencePresent = procurementReceiptId != null && receiptLineNumber != null
                && returnBaseQuantity != null && receiptSourceAccrualAmount != null;
        boolean allocationEvidenceAbsent = procurementReceiptId == null && receiptLineNumber == null
                && receiptAccrualJournalId == null && returnBaseQuantity == null && receiptSourceAccrualAmount == null;
        if (returnLinked ? !allocationEvidencePresent : !allocationEvidenceAbsent) {
            throw new IllegalArgumentException("Return credit evidence must be complete or absent.");
        }
        if (returnLinked) {
            if (supplierReturnId < 1 || procurementReceiptId < 1 || receiptLineNumber < 1
                    || returnBaseQuantity.signum() <= 0 || returnBaseQuantity.scale() > 6
                    || receiptSourceAccrualAmount.signum() < 0 || receiptSourceAccrualAmount.scale() > 2
                    || receiptAccrualJournalId != null && receiptAccrualJournalId < 1
                    || receiptAccrualJournalId == null && receiptSourceAccrualAmount.signum() != 0) {
                throw new IllegalArgumentException("Return credit evidence is invalid.");
            }
            returnBaseQuantity = returnBaseQuantity.setScale(6, RoundingMode.UNNECESSARY);
            receiptSourceAccrualAmount = receiptSourceAccrualAmount.setScale(2, RoundingMode.UNNECESSARY);
        }
    }

    /**
     * Preserves construction of an unlinked generic credit line.
     *
     * @param lineNumber one-based credit-note line number
     * @param invoiceLineNumber source supplier-invoice line number
     * @param skuId source Catalog SKU when present
     * @param skuCode source SKU code snapshot when present
     * @param description credited line description
     * @param quantity credited invoice-unit quantity
     * @param unitPrice source invoice unit price
     * @param taxCategory source invoice tax category
     * @param taxRate source invoice tax rate
     * @param taxInclusive whether the source invoice amount includes tax
     * @param netAmount credit-line net amount
     * @param taxAmount credit-line tax amount
     * @param grossAmount credit-line gross amount
     */
    public PayableCreditLine(int lineNumber, int invoiceLineNumber, Long skuId, String skuCode,
                             String description, BigDecimal quantity, BigDecimal unitPrice,
                             String taxCategory, BigDecimal taxRate, boolean taxInclusive,
                             BigDecimal netAmount, BigDecimal taxAmount, BigDecimal grossAmount) {
        this(lineNumber, invoiceLineNumber, skuId, skuCode, description, quantity, unitPrice,
                taxCategory, taxRate, taxInclusive, netAmount, taxAmount, grossAmount,
                null, null, null, null, null, null);
    }
}
