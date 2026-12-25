// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.time.Instant;
import java.util.Objects;

/** Durable metadata for one materialized, entity-scoped forward production trace.
 *
 * @param entityId owning legal entity
 * @param source requested root lot or serial identity
 * @param asOf inclusive source-evidence cutoff
 * @param capturedAt Workflow time when source evidence was materialized
 * @param snapshotToken opaque entity-bound token for reading stable pages
 * @param total number of materialized links
 * @param completeness evidence status; COMPLETE with zero links means a verified empty trace
 */
public record ProductionGenealogySnapshot(long entityId, ProductionLotIdentity source, Instant asOf,
                                          Instant capturedAt, String snapshotToken, long total,
                                          ProductionGenealogyCompleteness completeness) {
    /** Validates and snapshots one durable genealogy cursor. */
    public ProductionGenealogySnapshot {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(asOf, "asOf");
        Objects.requireNonNull(capturedAt, "capturedAt");
        Objects.requireNonNull(snapshotToken, "snapshotToken");
        Objects.requireNonNull(completeness, "completeness");
        if (entityId < 1 || total < 0 || snapshotToken.isBlank() || asOf.isAfter(capturedAt)) {
            throw new IllegalArgumentException("Production genealogy snapshot is invalid.");
        }
    }
}