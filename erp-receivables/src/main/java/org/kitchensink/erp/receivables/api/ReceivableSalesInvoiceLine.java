// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

import java.math.BigDecimal;

/** A billable Sales order line and its captured transaction-currency amount snapshots. */
public record ReceivableSalesInvoiceLine(int salesOrderLineNumber, BigDecimal quantity, Long shipmentId,
                                         BigDecimal netAmount, BigDecimal taxAmount, BigDecimal grossAmount) {}