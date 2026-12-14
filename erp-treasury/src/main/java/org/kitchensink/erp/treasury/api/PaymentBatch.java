// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.treasury.api;

import java.time.Instant;
import java.util.List;

/** Settlement reference batch linking already-posted AP payments (no GL re-post). */
public record PaymentBatch(long id, long entityId, String reference, String sourceKey,
                           String status, Instant createdAt, List<Long> payablePaymentIds) {
    /** Defensively copies payment identifiers. */
    public PaymentBatch {
        payablePaymentIds = List.copyOf(payablePaymentIds);
    }
}
