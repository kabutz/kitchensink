// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.math.BigDecimal;
import java.util.Objects;

/** One aggregate-only physical return row for a customer, order, or SKU and unit.
 * @param dimension grouping basis
 * @param dimensionId entity-scoped customer/order/SKU identifier
 * @param reference captured customer/order reference or SKU code
 * @param name captured customer name or product description; order rows use their references
 * @param unitCode captured Sales unit; unlike units are not combined
 * @param receivedReturnCount distinct receipts contributing to this group and unit
 * @param receivedQuantity physically received quantity, without a financial effect
 */
public record SalesReceivedReturnGroup(SalesReceivedReturnDimension dimension, String dimensionId, String reference,
        String name, String unitCode, long receivedReturnCount, BigDecimal receivedQuantity) {
    /** Validates aggregate identity, count and quantity.
     * @throws NullPointerException if required identity or quantity is missing
     * @throws IllegalArgumentException if identity, count, or quantity is invalid
     */
    public SalesReceivedReturnGroup {
        Objects.requireNonNull(dimension, "dimension");
        Objects.requireNonNull(dimensionId, "dimensionId");
        Objects.requireNonNull(reference, "reference");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(unitCode, "unitCode");
        Objects.requireNonNull(receivedQuantity, "receivedQuantity");
        if (dimensionId.isBlank() || reference.isBlank() || name.isBlank() || unitCode.isBlank()
                || receivedReturnCount < 1 || receivedQuantity.signum() <= 0) {
            throw new IllegalArgumentException("Sales received-return group is invalid.");
        }
    }
}