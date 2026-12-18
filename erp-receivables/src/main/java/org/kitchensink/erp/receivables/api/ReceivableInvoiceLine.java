// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

import java.math.BigDecimal;

/** Immutable invoice line with commercial and tax snapshots.
 * @param taxRuleId effective Pricing rule identifier, or {@code null} for legacy sources without a rule reference
 */
public record ReceivableInvoiceLine(int lineNumber, Integer salesOrderLineNumber, Long shipmentId,
                                    Long skuId, String skuCode, String description,
                                    BigDecimal quantity, BigDecimal unitPrice,
                                    String taxCategory, Long taxRuleId, BigDecimal taxRate, boolean taxInclusive,
                                    BigDecimal netAmount, BigDecimal taxAmount, BigDecimal grossAmount,
                                    BigDecimal creditedQuantity) {}
