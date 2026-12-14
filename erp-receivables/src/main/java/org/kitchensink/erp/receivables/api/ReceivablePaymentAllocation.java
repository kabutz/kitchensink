// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

import java.math.BigDecimal;
import java.time.Instant;

/** Allocation of a payment receipt against one posted invoice. */
public record ReceivablePaymentAllocation(long id, long paymentId, long invoiceId, String invoiceReference,
                                          BigDecimal amount, Instant allocatedAt) {}
