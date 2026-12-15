// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.util.Objects;

/** Estimated time requirement for one routing step at one work center.
 *
 * @param sequence positive routing order
 * @param workCenterId opaque work-center identifier
 * @param setupMinutes one-time setup minutes for this work-order operation
 * @param runMinutesPerUnit run minutes per unit of the routed SKU
 */
public record RoutingOperation(int sequence, long workCenterId, BigDecimal setupMinutes,
                               BigDecimal runMinutesPerUnit) {
    /**
     * Creates an operation with unique positive sequence/center identifiers and non-negative setup time.
     *
     * @param sequence positive routing order
     * @param workCenterId opaque work-center identifier
     * @param setupMinutes one-time setup minutes for this work-order operation
     * @param runMinutesPerUnit run minutes per unit of the routed SKU
     * @throws IllegalArgumentException if identifiers or minute values are invalid
     * @throws NullPointerException if a required value is null
     */
    public RoutingOperation {
        Objects.requireNonNull(setupMinutes, "setupMinutes");
        Objects.requireNonNull(runMinutesPerUnit, "runMinutesPerUnit");
        if (sequence < 1 || workCenterId < 1 || setupMinutes.signum() < 0 || runMinutesPerUnit.signum() <= 0) {
            throw new IllegalArgumentException("Routing operation identity and time estimates are invalid");
        }
    }
}