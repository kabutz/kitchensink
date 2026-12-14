// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.api;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Same-entity cost-center transfer; no journal is posted. History is ordered by effective date and then transfer ID,
 * so same-day moves follow their persisted sequence.
 * @param id stable entity-scoped transfer identifier
 * @param entityId owning legal entity
 * @param assetId transferred asset
 * @param fromCostCenterId previous cost center, if assigned
 * @param toCostCenterId new cost center, if assigned
 * @param transferredOn effective transfer date no earlier than the latest recorded transfer
 * @param reason transfer rationale
 * @param createdAt transfer creation instant
 */
public record AssetTransfer(long id, long entityId, long assetId, Long fromCostCenterId,
                            Long toCostCenterId, LocalDate transferredOn, String reason, Instant createdAt) {
}