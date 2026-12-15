// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/** Persisted RMA linked to the Service ticket that owns its immutable customer/equipment/warranty snapshots.
 *
 * @param id stable RMA identifier
 * @param entityId owning legal entity
 * @param requestKey original create idempotency key
 * @param reference entity-unique RMA reference
 * @param sourceTicket linked Service ticket and its immutable source/warranty snapshots
 * @param reason reported reason for return
 * @param estimatePreview exact pre-tax labor and part estimate
 * @param coveredChargePreview provisional warranty/customer candidate allocation
 * @param status current RMA state
 * @param createdAt opening instant
 * @param updatedAt last transition instant
 * @param history append-only ordered RMA events
 */
public record ServiceRma(long id, long entityId, String requestKey, String reference, ServiceTicket sourceTicket,
                         String reason, ServiceEstimatePreview estimatePreview,
                         ServiceCoveredChargePreview coveredChargePreview,
                         ServiceRmaStatus status, Instant createdAt, Instant updatedAt,
                         List<ServiceRmaHistoryEntry> history) {
    /** Validates immutable source snapshots, exact estimates, candidate conservation and history.
     *
     * @param id stable RMA identifier
     * @param entityId owning legal entity
     * @param requestKey original create idempotency key
     * @param reference entity-unique RMA reference
     * @param sourceTicket linked Service ticket and its immutable source/warranty snapshots
     * @param reason reported reason for return
     * @param estimatePreview exact pre-tax labor and part estimate
     * @param coveredChargePreview provisional warranty/customer candidate allocation
     * @param status current RMA state
     * @param createdAt opening instant
     * @param updatedAt last transition instant
     * @param history append-only ordered RMA events
     * @throws NullPointerException if a required snapshot is {@code null}
     * @throws IllegalArgumentException if identities, amounts, warranty or history disagree
     */
    public ServiceRma {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(reference, "reference");
        Objects.requireNonNull(sourceTicket, "sourceTicket");
        Objects.requireNonNull(reason, "reason");
        Objects.requireNonNull(estimatePreview, "estimatePreview");
        Objects.requireNonNull(coveredChargePreview, "coveredChargePreview");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(updatedAt, "updatedAt");
        Objects.requireNonNull(history, "history");
        history = List.copyOf(history);
        if (id < 1 || entityId < 1 || requestKey.isBlank() || reference.isBlank()
                || sourceTicket.entityId() != entityId
                || reason.isBlank() || !sourceTicket.warrantyCoverage().equals(estimatePreview.warrantyCoverage())
                || coveredChargePreview.reviewStatus() != estimatePreview.reviewStatus()
                || coveredChargePreview.estimateTotal().amount().compareTo(estimatePreview.totalAmount().amount()) != 0
                || !coveredChargePreview.estimateTotal().currency().equals(estimatePreview.totalAmount().currency())
                || history.isEmpty() || history.getLast().toStatus() != status) {
            throw new IllegalArgumentException("Service RMA source, estimate, allocation or history is inconsistent.");
        }
    }
}