// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

import java.math.BigDecimal;

/** Customer invoice line with optional Catalog SKU and Pricing tax category. */
public record ManualInvoiceLineRequest(Long skuId, String description, BigDecimal quantity,
                                       BigDecimal unitPrice, String taxCategoryCode) {}
