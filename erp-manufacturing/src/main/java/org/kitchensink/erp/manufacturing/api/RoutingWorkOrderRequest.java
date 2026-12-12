// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/** Caller-supplied planned order identity and route-selection date for a schedule preview.
 *
 * @param workOrderReference stable reference unique in the schedule request
 * @param skuId Catalog SKU to produce
 * @param quantity positive planned output in the Catalog base unit
 * @param routingEffectiveOn explicit date used to select an effective route
 * @param dueDate required completion date
 */
public record RoutingWorkOrderRequest(String workOrderReference, long skuId, BigDecimal quantity,
                                      LocalDate routingEffectiveOn, LocalDate dueDate) {
    /** Validates the draft scheduling input. */
    public RoutingWorkOrderRequest {
        Objects.requireNonNull(workOrderReference, "workOrderReference");
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(routingEffectiveOn, "routingEffectiveOn");
        Objects.requireNonNull(dueDate, "dueDate");
        workOrderReference = workOrderReference.trim();
        if (workOrderReference.isEmpty() || workOrderReference.length() > 100
                || workOrderReference.codePoints().anyMatch(Character::isISOControl)
                || skuId < 1 || quantity.signum() <= 0 || routingEffectiveOn.isAfter(dueDate)) {
            throw new IllegalArgumentException("Routing work-order identity, quantity or dates are invalid");
        }
    }
}