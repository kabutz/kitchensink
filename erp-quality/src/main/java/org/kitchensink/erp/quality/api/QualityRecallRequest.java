// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import java.util.Objects;

/** Caller-supplied facts for a persisted recall report; evidence is always obtained through Quality's provider port.
 *
 * @param sourceIdentity exact traceable source identity
 */
public record QualityRecallRequest(QualityRecallSourceIdentity sourceIdentity, String reason) {
    /** Validates and snapshots the request reason. */
    public QualityRecallRequest {
        Objects.requireNonNull(sourceIdentity, "sourceIdentity");
        if (reason == null || reason.isBlank() || reason.strip().length() > 240) {
            throw new IllegalArgumentException("A factual recall reason of at most 240 characters is required.");
        }
        reason = reason.strip();
    }
}