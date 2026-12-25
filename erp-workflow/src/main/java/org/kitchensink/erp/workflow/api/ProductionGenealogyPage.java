// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/** Immutable bounded page of persisted source-to-output genealogy links.
 *
 * @param entityId owning legal entity
 * @param asOf source-evidence cutoff captured when the token was created
 * @param snapshotToken entity-bound token returned by {@link ProductionGenealogySnapshot}
 * @param page zero-based page number from 0 through 999
 * @param size requested page size
 * @param total number of materialized links
 * @param hasNext whether another page is available within the page bound
 * @param completeness evidence status of the snapshot and requested page bound
 * @param entries verified links in deterministic work-order/run/movement order
 */
public record ProductionGenealogyPage(long entityId, Instant asOf, String snapshotToken, int page, int size,
                                      long total, boolean hasNext, ProductionGenealogyCompleteness completeness,
                                      List<ProductionGenealogyLink> entries) {
    /** Validates page metadata and defensively copies immutable links. */
    public ProductionGenealogyPage {
        Objects.requireNonNull(asOf, "asOf");
        Objects.requireNonNull(snapshotToken, "snapshotToken");
        Objects.requireNonNull(completeness, "completeness");
        entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
        if (entityId < 1 || page < 0 || page > 999 || size < 1 || size > 100
                || total < 0 || snapshotToken.isBlank()) {
            throw new IllegalArgumentException("Production genealogy page metadata is invalid.");
        }
    }
}