// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import java.time.Instant;
import org.kitchensink.erp.foundation.api.Actor;

/** Quality-owned port for authoritative, independently captured recall-source evidence. */
@FunctionalInterface
public interface QualityRecallEvidenceProvider {
    /** Captures owner-source evidence for one root identity without accepting caller-supplied evidence rows.
     *
     * <p>Implementations must retain each source's own token, cutoff, capture time and completeness. The returned
     * snapshots are independent; a common cutoff does not claim a globally consistent database snapshot.</p>
     *
     * @param actor authorized report creator
     * @param entityId selected legal entity
     * @param sourceIdentity exact lot or serial root
     * @param asOf inclusive requested evidence cutoff
     * @return immutable owner evidence snapshot
     */
    QualityRecallEvidenceSnapshot capture(Actor actor, long entityId, QualityRecallSourceIdentity sourceIdentity,
                                          Instant asOf);
}