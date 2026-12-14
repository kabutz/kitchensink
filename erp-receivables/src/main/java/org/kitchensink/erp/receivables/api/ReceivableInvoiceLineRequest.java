// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

import java.math.BigDecimal;

/** Sales-sourced invoice line: bill a positive quantity from one order line. */
public record ReceivableInvoiceLineRequest(int salesOrderLineNumber, BigDecimal quantity,
                                           Long shipmentId) {}
