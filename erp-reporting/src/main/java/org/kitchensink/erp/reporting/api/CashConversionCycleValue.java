// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Cash conversion cycle total, available only when DSO, DIO, and DPO are all available.
 *
 * @param status total availability
 * @param days CCC in days, rounded to two decimals, or null when unavailable
 * @param unavailableReason explanation when one or more components are unavailable
 */
public record CashConversionCycleValue(CashConversionStatus status, BigDecimal days, String unavailableReason) {
    /** Validates that an available total has a value and an unavailable total gives its limiting reason. */
    public CashConversionCycleValue {
        Objects.requireNonNull(status, "status");
        if (status == CashConversionStatus.AVAILABLE) {
            Objects.requireNonNull(days, "days");
            if (unavailableReason != null) {
                throw new IllegalArgumentException("An available cycle total cannot have an unavailable reason.");
            }
        } else if (days != null || unavailableReason == null || unavailableReason.isBlank()) {
            throw new IllegalArgumentException("An unavailable cycle total requires a reason and no day result.");
        }
    }
}