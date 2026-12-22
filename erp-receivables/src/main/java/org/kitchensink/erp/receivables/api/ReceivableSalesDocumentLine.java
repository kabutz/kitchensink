// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

import java.math.BigDecimal;
import java.util.Objects;

/** A captured Sales invoice or adjustment line linked to its originating Sales and invoice lines. */
public record ReceivableSalesDocumentLine(int lineNumber, Integer invoiceLineNumber,
                                          Integer salesOrderLineNumber, Long shipmentId,
                                          Long skuId, String skuCode, String description,
                                          BigDecimal quantity, BigDecimal netAmount,
                                          BigDecimal taxAmount, BigDecimal grossAmount, Bucket bucket) {
    /** Separates catalog products from shipping and other lines without a SKU. */
    public enum Bucket {
        /** The line retains a stable Catalog SKU identity. */
        PRODUCT,
        /** The line has no SKU and must not be allocated to a product. */
        NON_PRODUCT
    }

    /** Validates the copied source identity and amount snapshots. */
    public ReceivableSalesDocumentLine {
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(netAmount, "netAmount");
        Objects.requireNonNull(taxAmount, "taxAmount");
        Objects.requireNonNull(grossAmount, "grossAmount");
        Objects.requireNonNull(bucket, "bucket");
        if (lineNumber < 1 || invoiceLineNumber != null && invoiceLineNumber < 1
                || salesOrderLineNumber != null && salesOrderLineNumber < 1
                || shipmentId != null && shipmentId < 1 || skuId != null && skuId < 1
                || quantity.signum() <= 0 || netAmount.signum() < 0 || taxAmount.signum() < 0
                || grossAmount.signum() < 0
                || (skuId == null) != (bucket == Bucket.NON_PRODUCT)) {
            throw new IllegalArgumentException("Invalid posted Sales document line snapshot.");
        }
    }
}