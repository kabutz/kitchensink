// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.util.List;
import java.util.Optional;
import org.kitchensink.erp.foundation.api.Actor;

/** Publishes immutable entity-scoped Service skill classifications for future tickets. */
public interface ServiceSkillMappingService {
    /** Publishes or replays a complete replacement mapping revision.
     * Same-key/same-content retries return their original revision; a new key with content equal to the active
     * revision returns that revision and is recorded against it without creating a new revision.
     * @param actor administrator publishing the classification
     * @param entityId owning legal entity
     * @param idempotencyKey stable entity-scoped retry key
     * @param entries complete issue-code classification set
     * @return the new or previously published immutable revision
     * @throws IllegalArgumentException for invalid content or changed key reuse
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    ServiceSkillMappingRevision publishRevision(Actor actor, long entityId, String idempotencyKey,
                                                List<ServiceSkillMappingEntry> entries);

    /** Reads the latest immutable mapping revision for an authorized entity.
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @return the latest revision, or empty when no revision has been published
     * @throws IllegalArgumentException for a missing entity
     * @throws SecurityException when the actor cannot access the entity
     */
    Optional<ServiceSkillMappingRevision> activeRevision(Actor actor, long entityId);
}