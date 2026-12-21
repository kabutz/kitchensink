// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

import java.math.BigDecimal;

/**
 * One supplier/purchase-order/currency group of posted AP documents for a date-bounded report.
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
public record PurchaseOrderSpendAggregate(long entityId, long supplierId, String supplierReference,
                                          String supplierName, long purchaseOrderId,
                                          String purchaseOrderReference, String currency,
                                          long postedInvoiceCount, BigDecimal postedInvoiceNetAmount,
                                          BigDecimal postedInvoiceTaxAmount, BigDecimal postedInvoiceGrossAmount,
                                          long postedCreditCount, BigDecimal postedCreditNetAmount,
                                          BigDecimal postedCreditTaxAmount, BigDecimal postedCreditGrossAmount,
                                          long invoiceLineCount, long invoiceLinesWithReceiptAllocations,
                                          long invoiceLinesWithoutReceiptAllocations, long receiptAllocationCount,
                                          long receiptAllocationsWithSourceAmount,
                                          long receiptAllocationsWithoutSourceAmount) {
    /**
     * Net document-date spend; a credit-only period can correctly produce a negative value.
     *
     * @return posted PO invoice net less linked posted credit net, without clamping negative values
     */
    public BigDecimal postedPoNetSpend() {
        return postedInvoiceNetAmount.subtract(postedCreditNetAmount);
    }
}