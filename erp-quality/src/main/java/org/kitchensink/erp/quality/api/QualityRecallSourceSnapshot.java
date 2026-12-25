// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import java.time.Instant;
import java.util.Objects;

/** Immutable metadata for one independently captured owner-source snapshot.
 *
 * @param source source whose evidence was captured
 * @param snapshotToken opaque source-owned page token, or null when unavailable/untraceable
 * @param asOf inclusive source evidence cutoff
 * @param capturedAt source capture time
 * @param highWaterMark source-native high-water mark, when explicitly exposed
 * @param total exact source evidence count at this snapshot
 * @param completeness source completeness; a complete empty result is a verified empty source
 */
public record QualityRecallSourceSnapshot(QualityRecallSource source, String snapshotToken, Instant asOf,
                                          Instant capturedAt, Long highWaterMark, long total,
                                          QualityRecallEvidenceCompleteness completeness) {
    /** Validates immutable source snapshot metadata. */
    public QualityRecallSourceSnapshot {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(asOf, "asOf");
        Objects.requireNonNull(capturedAt, "capturedAt");
        Objects.requireNonNull(completeness, "completeness");
        if (total < 0 || highWaterMark != null && highWaterMark < 0 || asOf.isAfter(capturedAt)) {
            throw new IllegalArgumentException("Recall source snapshot metadata is invalid.");
        }
        if (completeness == QualityRecallEvidenceCompleteness.COMPLETE
                || completeness == QualityRecallEvidenceCompleteness.INCOMPLETE) {
            if (snapshotToken == null || snapshotToken.isBlank()) {
                throw new IllegalArgumentException("A captured source snapshot requires its opaque token.");
            }
        } else if (snapshotToken != null && snapshotToken.isBlank()) {
            throw new IllegalArgumentException("A source token must be absent or nonblank.");
        }
    }
}