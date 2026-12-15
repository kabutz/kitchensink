// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

import java.math.BigDecimal;
import java.time.Instant;

/** Allocation of a supplier payment to one posted invoice. */
public record PayablePaymentAllocation(long id, long invoiceId, BigDecimal amount,
                                       String allocatedBy, Instant allocatedAt) {}
