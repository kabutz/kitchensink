// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Persisted non-posting dunning simulation snapshot for operator history. */
public record DunningRun(long id, long entityId, String sourceKey, LocalDate asOf,
                         int noticeCount, Instant createdAt, List<DunningNotice> notices) {
    /** Defensively copies notices. */
    public DunningRun {
        notices = List.copyOf(notices);
    }
}
