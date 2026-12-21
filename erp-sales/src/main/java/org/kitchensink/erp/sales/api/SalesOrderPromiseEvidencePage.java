// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

import java.time.Instant;
import java.util.List;

/** One bounded page from an immutable, token-bound Sales promise-evidence snapshot.
 * @param entries deterministic order/event/line rows
 * @param asOf inclusive event and order creation cutoff
 * @param snapshotWatermark transaction-serialized Sales evidence watermark
 * @param snapshotToken opaque token to reuse for every page in this snapshot
 * @param page zero-based page index
 * @param size requested page size
 * @param total total matching evidence rows in this snapshot
 * @param hasNext whether another page exists
 */
public record SalesOrderPromiseEvidencePage(List<SalesOrderPromiseEvidence> entries, Instant asOf,
                                            long snapshotWatermark, String snapshotToken, int page, int size,
                                            long total, boolean hasNext) {
    /** Defensively copies the evidence rows. */
    public SalesOrderPromiseEvidencePage {
        entries = List.copyOf(entries);
    }
}