// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

import java.time.Instant;
import java.time.LocalDate;

/** An append-only event recording an entity's role-to-account mapping change.
 * @param historyId stable history entry identifier
 * @param entityId owning legal entity
 * @param role accounting posting role
 * @param accountId mapped account identifier, or {@code null} when the role was cleared
 * @param effectiveOn business date on which the mapping change was recorded
 * @param changedAt database timestamp at which the mapping change was recorded
 */
public record AccountMappingHistoryEvent(long historyId, long entityId, AccountRole role, Long accountId,
                                         LocalDate effectiveOn, Instant changedAt) {}