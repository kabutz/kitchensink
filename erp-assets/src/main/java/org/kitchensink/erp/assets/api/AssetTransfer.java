// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.api;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Same-entity cost-center transfer; no journal is posted.
 * @param id stable entity-scoped transfer identifier
 * @param entityId owning legal entity
 * @param assetId transferred asset
 * @param fromCostCenterId previous cost center, if assigned
 * @param toCostCenterId new cost center, if assigned
 * @param transferredOn effective transfer date
 * @param reason transfer rationale
 * @param createdAt transfer creation instant
 */
public record AssetTransfer(long id, long entityId, long assetId, Long fromCostCenterId,
                            Long toCostCenterId, LocalDate transferredOn, String reason, Instant createdAt) {
}