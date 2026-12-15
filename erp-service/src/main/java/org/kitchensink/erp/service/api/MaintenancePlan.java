// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Persisted entity-scoped preventive-maintenance plan with immutable asset and event snapshots.
 *
 * @param id stable Service plan identifier
 * @param entityId owning legal entity
 * @param planReference operator reference unique in the entity
 * @param installedAssetId registered Service asset
 * @param assetSerialCode serial snapshot at plan creation
 * @param skuId Catalog SKU identifier snapshot
 * @param skuCode Catalog SKU code snapshot
 * @param skuName Catalog SKU name snapshot
 * @param intervalDays positive calendar-day recurrence interval
 * @param firstDueOn immutable initial due date supplied at plan creation
 * @param lastCompletedOn latest operator-recorded completion, if any
 * @param nextDueOn first active occurrence in the recurring schedule
 * @param state current lifecycle state
 * @param createdAt UTC plan creation timestamp
 * @param history append-only plan lifecycle events
 */
public record MaintenancePlan(long id, long entityId, String planReference, long installedAssetId,
                             String assetSerialCode, long skuId, String skuCode, String skuName,
                             int intervalDays, LocalDate firstDueOn, Optional<LocalDate> lastCompletedOn,
                             LocalDate nextDueOn,
                             MaintenancePlanState state, Instant createdAt,
                             List<MaintenancePlanHistoryEntry> history) {
    /** Copies history and validates the persisted plan snapshot. */
    public MaintenancePlan {
        Objects.requireNonNull(planReference, "planReference");
        Objects.requireNonNull(assetSerialCode, "assetSerialCode");
        Objects.requireNonNull(skuCode, "skuCode");
        Objects.requireNonNull(skuName, "skuName");
        Objects.requireNonNull(firstDueOn, "firstDueOn");
        Objects.requireNonNull(lastCompletedOn, "lastCompletedOn");
        Objects.requireNonNull(nextDueOn, "nextDueOn");
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(history, "history");
        planReference = planReference.trim();
        history = List.copyOf(history);
        if (id < 1 || entityId < 1 || installedAssetId < 1 || skuId < 1 || planReference.isEmpty()
                || planReference.length() > 80 || assetSerialCode.isBlank() || skuCode.isBlank() || skuName.isBlank()
                || intervalDays < 1 || intervalDays > 3650 || history.isEmpty()
                || lastCompletedOn.filter(date -> !nextDueOn.isAfter(date)).isPresent()) {
            throw new IllegalArgumentException("Maintenance plan snapshot is incomplete or inconsistent");
        }
        MaintenancePlanHistoryEntry lastEvent = history.getLast();
        if (lastEvent.toState() != state) {
            throw new IllegalArgumentException("Maintenance plan state does not match its latest history event");
        }
    }
}