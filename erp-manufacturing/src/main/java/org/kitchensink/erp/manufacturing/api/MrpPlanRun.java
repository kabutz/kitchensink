// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/** Persisted, entity-scoped MRP result with planning-only suggestions and immutable creation history.
 *
 * @param id stable entity-local run identifier
 * @param entityId owning legal entity
 * @param requestKey entity-local idempotency key
 * @param requestSnapshot immutable demand, supply and policy inputs used for planning
 * @param plan exact calculated balances and suggestions
 * @param createdAt UTC persistence timestamp
 * @param history append-only creation history
 * @param plannedOrders persisted suggestion rows with stable identifiers
 */
public record MrpPlanRun(long id, long entityId, String requestKey, MrpPlanRequest requestSnapshot,
                         MrpPlan plan, Instant createdAt, List<MrpPlanHistoryEntry> history,
                         List<MrpPlannedOrder> plannedOrders) {
    /** Copies collections and verifies persisted order rows match the calculated output. */
    public MrpPlanRun {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(requestSnapshot, "requestSnapshot");
        Objects.requireNonNull(plan, "plan");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(history, "history");
        Objects.requireNonNull(plannedOrders, "plannedOrders");
        history = List.copyOf(history);
        plannedOrders = List.copyOf(plannedOrders);
        if (id < 1 || entityId < 1 || requestKey.isBlank() || requestKey.length() > 80 || history.size() != 1
                || !requestSnapshot.asOf().equals(plan.asOf()) || !requestSnapshot.through().equals(plan.through())
                || !history.getFirst().occurredAt().equals(createdAt)
                || plannedOrders.size() != plan.skuPlans().stream().mapToInt(row -> row.suggestions().size()).sum()) {
            throw new IllegalArgumentException("Persisted MRP plan run is incomplete");
        }
        List<MrpOrderSuggestion> suggestions = plan.skuPlans().stream()
                .flatMap(row -> row.suggestions().stream()).toList();
        for (int index = 0; index < plannedOrders.size(); index++) {
            MrpPlannedOrder order = plannedOrders.get(index);
            if (order.planRunId() != id || order.sequenceNumber() != index + 1
                    || !order.suggestion().equals(suggestions.get(index))) {
                throw new IllegalArgumentException("Persisted MRP order rows must match the plan in sequence");
            }
        }
    }
}