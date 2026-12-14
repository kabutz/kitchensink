// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

import java.time.Instant;

/** Accounting close overlay for a platform-owned fiscal period. */
public record PeriodClose(long entityId, long fiscalPeriodId, String periodName,
                          boolean closed, String reason, String changedBy, Instant changedAt) {}
