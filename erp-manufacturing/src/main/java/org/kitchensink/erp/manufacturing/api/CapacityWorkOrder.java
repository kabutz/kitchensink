// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

/** Caller-supplied draft work-order snapshot for a capacity preview.
 *
 * @param workOrderReference stable work-order reference unique in the schedule request
 * @param skuId Catalog identifier of the planned SKU
 * @param unitCode Catalog base unit of the planned quantity
 * @param quantity positive planned production quantity
 * @param dueDate required completion date
 * @param releaseOn optional earliest date the order may consume capacity
 * @param routing already-selected immutable routing snapshot
 */
public record CapacityWorkOrder(String workOrderReference, long skuId, String unitCode, BigDecimal quantity,
                                LocalDate dueDate, Optional<LocalDate> releaseOn, RoutingSnapshot routing) {
    /** Retains the legacy planning-date lower bound when no per-order release date was supplied.
     *
     * @param workOrderReference stable work-order reference unique in the schedule request
     * @param skuId Catalog identifier of the planned SKU
     * @param unitCode Catalog base unit of the planned quantity
     * @param quantity positive planned production quantity
     * @param dueDate required completion date
     * @param routing already-selected immutable routing snapshot
     */
    public CapacityWorkOrder(String workOrderReference, long skuId, String unitCode, BigDecimal quantity,
                             LocalDate dueDate, RoutingSnapshot routing) {
        this(workOrderReference, skuId, unitCode, quantity, dueDate, Optional.empty(), routing);
    }

    /** Creates a capacity request with an explicit earliest capacity date.
     *
     * @param workOrderReference stable work-order reference unique in the schedule request
     * @param skuId Catalog identifier of the planned SKU
     * @param unitCode Catalog base unit of the planned quantity
     * @param quantity positive planned production quantity
     * @param dueDate required completion date
     * @param releaseOn inclusive earliest date the order may consume capacity
     * @param routing already-selected immutable routing snapshot
     */
    public CapacityWorkOrder(String workOrderReference, long skuId, String unitCode, BigDecimal quantity,
                             LocalDate dueDate, LocalDate releaseOn, RoutingSnapshot routing) {
        this(workOrderReference, skuId, unitCode, quantity, dueDate,
                Optional.of(Objects.requireNonNull(releaseOn, "releaseOn")), routing);
    }
    /**
     * Creates a positive, referenced capacity request whose route matches its SKU and base unit.
     *
     * @param workOrderReference stable work-order reference unique in the schedule request
     * @param skuId Catalog identifier of the planned SKU
     * @param unitCode Catalog base unit of the planned quantity
     * @param quantity positive planned production quantity
     * @param dueDate required completion date
     * @param releaseOn optional earliest date the order may consume capacity
     * @param routing already-selected immutable routing snapshot
     * @throws IllegalArgumentException if identity, quantity, reference or route scope is invalid
     * @throws NullPointerException if a required value is null
     */
    public CapacityWorkOrder {
        Objects.requireNonNull(workOrderReference, "workOrderReference");
        Objects.requireNonNull(unitCode, "unitCode");
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(dueDate, "dueDate");
        Objects.requireNonNull(releaseOn, "releaseOn");
        Objects.requireNonNull(routing, "routing");
        workOrderReference = workOrderReference.trim();
        if (workOrderReference.isEmpty() || skuId < 1 || quantity.signum() <= 0) {
            throw new IllegalArgumentException("Work-order identity, reference and quantity are invalid");
        }
        unitCode = BomComponent.normalizeUnitCode(unitCode);
        if (routing.skuId() != skuId || !routing.outputUnitCode().equals(unitCode)) {
            throw new IllegalArgumentException("Routing SKU and output unit must match the work order");
        }
    }
}