// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.projects.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Immutable planned assignment; resource references are opaque and do not represent attendance.
 * @param id stable Projects-owned identifier
 * @param entityId owning legal entity
 * @param projectId owning project
 * @param taskId assigned task identifier
 * @param reference entity-unique allocation reference
 * @param resourceReference opaque caller-supplied employee/team reference
 * @param taskReference task reference snapshot
 * @param taskName task name snapshot
 * @param startsOn inclusive assignment start
 * @param endsOn inclusive assignment end
 * @param allocatedHours positive exact decimal planned hours
 * @param idempotencyKey entity-scoped create replay key
 * @param createdBy actor who created the plan
 * @param createdAt creation instant
 */
public record ProjectResourceAllocation(long id, long entityId, long projectId, long taskId,
                                        String reference, String resourceReference,
                                        String taskReference, String taskName,
                                        LocalDate startsOn, LocalDate endsOn,
                                        BigDecimal allocatedHours, String idempotencyKey,
                                        String createdBy, Instant createdAt) {
}