// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.projects.api;

import java.time.Instant;

/**
 * Directed predecessor-to-successor relation within one entity-owned project.
 * @param id stable Projects-owned identifier
 * @param entityId owning legal entity
 * @param projectId owning project
 * @param predecessorTaskId task that must finish first
 * @param successorTaskId dependent task
 * @param createdAt creation instant
 */
public record ProjectTaskDependency(long id, long entityId, long projectId,
                                    long predecessorTaskId, long successorTaskId,
                                    Instant createdAt) {
}
