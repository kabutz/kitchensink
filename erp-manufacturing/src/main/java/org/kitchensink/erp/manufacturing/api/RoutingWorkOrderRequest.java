// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

/** Caller-supplied planned order identity and route-selection date for a schedule preview.
 *
 * @param workOrderReference stable reference unique in the schedule request
 * @param skuId Catalog SKU to produce
 * @param quantity positive planned output in the Catalog base unit
 * @param routingEffectiveOn explicit date used to select an effective route
 * @param dueDate required completion date
 * @param releaseOn optional earliest date the order may consume capacity
 */
public record RoutingWorkOrderRequest(String workOrderReference, long skuId, BigDecimal quantity,
                                      LocalDate routingEffectiveOn, LocalDate dueDate,
                                      Optional<LocalDate> releaseOn) {
    /** Retains the planning-date lower bound when no per-order release date was supplied.
     *
     * @param workOrderReference stable reference unique in the schedule request
     * @param skuId Catalog SKU to produce
     * @param quantity positive planned output in the Catalog base unit
     * @param routingEffectiveOn explicit date used to select an effective route
     * @param dueDate required completion date
     */
    public RoutingWorkOrderRequest(String workOrderReference, long skuId, BigDecimal quantity,
                                   LocalDate routingEffectiveOn, LocalDate dueDate) {
        this(workOrderReference, skuId, quantity, routingEffectiveOn, dueDate, Optional.empty());
    }

    /** Creates a schedule request with an explicit earliest capacity date.
     *
     * @param workOrderReference stable reference unique in the schedule request
     * @param skuId Catalog SKU to produce
     * @param quantity positive planned output in the Catalog base unit
     * @param routingEffectiveOn explicit date used to select an effective route
     * @param dueDate required completion date
     * @param releaseOn inclusive earliest date the order may consume capacity
     */
    public RoutingWorkOrderRequest(String workOrderReference, long skuId, BigDecimal quantity,
                                   LocalDate routingEffectiveOn, LocalDate dueDate, LocalDate releaseOn) {
        this(workOrderReference, skuId, quantity, routingEffectiveOn, dueDate,
                Optional.of(Objects.requireNonNull(releaseOn, "releaseOn")));
    }

    /** Validates the draft scheduling input. */
    public RoutingWorkOrderRequest {
        Objects.requireNonNull(workOrderReference, "workOrderReference");
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(routingEffectiveOn, "routingEffectiveOn");
        Objects.requireNonNull(dueDate, "dueDate");
        Objects.requireNonNull(releaseOn, "releaseOn");
        workOrderReference = workOrderReference.trim();
        if (workOrderReference.isEmpty() || workOrderReference.length() > 100
                || workOrderReference.codePoints().anyMatch(Character::isISOControl)
                || skuId < 1 || quantity.signum() <= 0 || routingEffectiveOn.isAfter(dueDate)) {
            throw new IllegalArgumentException("Routing work-order identity, quantity or dates are invalid");
        }
    }
}