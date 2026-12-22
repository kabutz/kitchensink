// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

import java.math.BigDecimal;

/**
 * One supplier, spend-type, optional purchase-order, and currency group of posted AP documents.
 *
 * @param entityId owning legal entity
 * @param supplierId supplier identity snapshot identifier
 * @param supplierReference supplier reference snapshot
 * @param supplierName supplier display-name snapshot
 * @param spendType identifies PO spend or a separate non-PO expense group
 * @param purchaseOrderId linked purchase-order identifier, null for non-PO expense groups
 * @param purchaseOrderReference purchase-order reference snapshot, null for non-PO expense groups
 * @param currency transaction currency of the posted documents
 * @param postedInvoiceCount number of posted invoices of this spend type dated in the requested interval
 * @param postedInvoiceNetAmount net amount of those invoices
 * @param postedInvoiceTaxAmount tax amount of those invoices
 * @param postedInvoiceGrossAmount gross amount of those invoices
 * @param postedCreditCount number of linked posted credits of this spend type dated in the requested interval
 * @param postedCreditNetAmount net amount of those credits
 * @param postedCreditTaxAmount tax amount of those credits
 * @param postedCreditGrossAmount gross amount of those credits
 * @param invoiceLineCount number of in-range invoice lines with PO receipt-coverage meaning
 * @param invoiceLinesWithReceiptAllocations PO invoice lines with one or more persisted receipt allocations
 * @param invoiceLinesWithoutReceiptAllocations PO invoice lines without persisted receipt allocations
 * @param receiptAllocationCount number of receipt-allocation rows on in-range PO invoice lines
 * @param receiptAllocationsWithSourceAmount PO allocation rows with a persisted source amount
 * @param receiptAllocationsWithoutSourceAmount PO allocation rows with no persisted source amount
 */
public record PurchaseOrderSpendAggregate(long entityId, long supplierId, String supplierReference,
                                          String supplierName, SpendType spendType, Long purchaseOrderId,
                                          String purchaseOrderReference, String currency,
                                          long postedInvoiceCount, BigDecimal postedInvoiceNetAmount,
                                          BigDecimal postedInvoiceTaxAmount, BigDecimal postedInvoiceGrossAmount,
                                          long postedCreditCount, BigDecimal postedCreditNetAmount,
                                          BigDecimal postedCreditTaxAmount, BigDecimal postedCreditGrossAmount,
                                          long invoiceLineCount, long invoiceLinesWithReceiptAllocations,
                                          long invoiceLinesWithoutReceiptAllocations, long receiptAllocationCount,
                                          long receiptAllocationsWithSourceAmount,
                                          long receiptAllocationsWithoutSourceAmount) {
    /** Separates PO documents from non-PO expense documents within one supplier/currency result page. */
    public enum SpendType {
        /** Supplier invoices and credits linked to a purchase order. */
        PURCHASE_ORDER,
        /** Supplier expense invoices and credits without a purchase-order link. */
        NON_PO_EXPENSE
    }

    /**
     * Net document-date spend; a credit-only period can correctly produce a negative value.
     *
     * @return posted invoice net less linked posted credit net for this spend group
     */
    public BigDecimal postedNetSpend() {
        return postedInvoiceNetAmount.subtract(postedCreditNetAmount);
    }

    /**
     * Preserves the original PO aggregate accessor for existing consumers.
     *
     * @return posted invoice net less linked posted credit net for this spend group
     * @deprecated Use {@link #postedNetSpend()} for PO and non-PO supplier spend groups.
     */
    @Deprecated
    public BigDecimal postedPoNetSpend() {
        return postedNetSpend();
    }

    /**
     * Preserves the original PO aggregate constructor for existing clients.
     *
     * @param entityId owning legal entity
     * @param supplierId supplier identity snapshot identifier
     * @param supplierReference supplier reference snapshot
     * @param supplierName supplier display-name snapshot
     * @param purchaseOrderId linked purchase-order identifier
     * @param purchaseOrderReference purchase-order reference snapshot
     * @param currency transaction currency of the posted documents
     * @param postedInvoiceCount number of posted PO invoices dated in the requested interval
     * @param postedInvoiceNetAmount net amount of those invoices
     * @param postedInvoiceTaxAmount tax amount of those invoices
     * @param postedInvoiceGrossAmount gross amount of those invoices
     * @param postedCreditCount number of linked posted credits dated in the requested interval
     * @param postedCreditNetAmount net amount of those credits
     * @param postedCreditTaxAmount tax amount of those credits
     * @param postedCreditGrossAmount gross amount of those credits
     * @param invoiceLineCount number of lines on in-range posted PO invoices
     * @param invoiceLinesWithReceiptAllocations invoice lines with one or more persisted receipt allocations
     * @param invoiceLinesWithoutReceiptAllocations invoice lines without persisted receipt allocations
     * @param receiptAllocationCount number of receipt-allocation rows on in-range posted invoice lines
     * @param receiptAllocationsWithSourceAmount allocation rows with a persisted source amount
     * @param receiptAllocationsWithoutSourceAmount allocation rows with no persisted source amount
     */
    public PurchaseOrderSpendAggregate(long entityId, long supplierId, String supplierReference,
                                       String supplierName, long purchaseOrderId, String purchaseOrderReference,
                                       String currency, long postedInvoiceCount, BigDecimal postedInvoiceNetAmount,
                                       BigDecimal postedInvoiceTaxAmount, BigDecimal postedInvoiceGrossAmount,
                                       long postedCreditCount, BigDecimal postedCreditNetAmount,
                                       BigDecimal postedCreditTaxAmount, BigDecimal postedCreditGrossAmount,
                                       long invoiceLineCount, long invoiceLinesWithReceiptAllocations,
                                       long invoiceLinesWithoutReceiptAllocations, long receiptAllocationCount,
                                       long receiptAllocationsWithSourceAmount,
                                       long receiptAllocationsWithoutSourceAmount) {
        this(entityId, supplierId, supplierReference, supplierName, SpendType.PURCHASE_ORDER, purchaseOrderId,
                purchaseOrderReference, currency, postedInvoiceCount, postedInvoiceNetAmount,
                postedInvoiceTaxAmount, postedInvoiceGrossAmount, postedCreditCount, postedCreditNetAmount,
                postedCreditTaxAmount, postedCreditGrossAmount, invoiceLineCount,
                invoiceLinesWithReceiptAllocations, invoiceLinesWithoutReceiptAllocations, receiptAllocationCount,
                receiptAllocationsWithSourceAmount, receiptAllocationsWithoutSourceAmount);
    }
}