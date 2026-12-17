// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

import java.math.BigDecimal;

/** Immutable evidence reversing one original Payables payment allocation. */
public record PayablePaymentAllocationReversal(long paymentAllocationId, long invoiceId,
                                               BigDecimal amount) {}