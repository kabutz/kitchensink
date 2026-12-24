// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/** One entity-wide end-of-day on-hand FIFO carrying value in functional currency. */
public record InventoryValuationDay(LocalDate date, BigDecimal value) {
    /** Validates and stores one dated, nonnegative carrying value. */
    public InventoryValuationDay {
        Objects.requireNonNull(date, "date");
        Objects.requireNonNull(value, "value");
        if (value.signum() < 0) {
            throw new IllegalArgumentException("On-hand FIFO value cannot be negative.");
        }
    }
}