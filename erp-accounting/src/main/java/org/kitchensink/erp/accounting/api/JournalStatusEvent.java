// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

import java.time.Instant;

/** Immutable journal lifecycle transition. */
public record JournalStatusEvent(int revision, JournalStatus fromStatus, JournalStatus toStatus,
                                 String changedBy, Instant changedAt, String reason) {}
