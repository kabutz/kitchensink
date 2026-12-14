// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

import java.time.Instant;

/** Append-only lifecycle event for an invoice, credit or payment. */
public record PayableHistory(long id, String fromStatus, String toStatus, String note,
                             String changedBy, Instant changedAt) {}
