// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

import java.math.BigDecimal;

/** One open invoice amount selected into a payment proposal. */
public record PaymentProposalLine(long invoiceId, String invoiceReference, long supplierId,
                                  String supplierName, BigDecimal amount) {}
