// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.treasury.api;

import java.time.Instant;

/** Append-only actor and time evidence for one executable-batch state transition. */
public record ExecutablePaymentBatchHistory(long id, long entityId, long batchId,
                                            ExecutablePaymentBatchStatus fromStatus,
                                            ExecutablePaymentBatchStatus toStatus,
                                            String changedBy, Instant changedAt, String reason) {}