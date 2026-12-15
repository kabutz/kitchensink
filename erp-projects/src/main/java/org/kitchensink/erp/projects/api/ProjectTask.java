// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.projects.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Planned work item; hours are exact decimal hours and are not attendance time.
 * @param id stable Projects-owned identifier
 * @param entityId owning legal entity
 * @param projectId owning project
 * @param reference entity-unique task reference
 * @param name display name
 * @param parentTaskId optional same-project parent task
 * @param startsOn inclusive planned start
 * @param endsOn inclusive planned end
 * @param plannedHours positive exact decimal estimate, not recorded attendance
 * @param status current task lifecycle state
 * @param createdAt creation instant
 */
public record ProjectTask(long id, long entityId, long projectId, String reference,
                          String name, Long parentTaskId, LocalDate startsOn,
                          LocalDate endsOn, BigDecimal plannedHours, ProjectTaskStatus status, Instant createdAt) {
}
