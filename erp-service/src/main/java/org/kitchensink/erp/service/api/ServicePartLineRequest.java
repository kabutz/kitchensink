// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** One requested part selection; Inventory owns its actual lot, serial, FIFO cost and movement line.
 *
 * @param skuId entity-owned Catalog SKU
 * @param quantity positive amount in the Catalog unit
 * @param unitCode Catalog unit for quantity
 * @param lotCode optional exact lot selection, or {@code null} for Inventory FIFO
 * @param serialNumbers optional exact serial selection
 * @param memo optional explanation copied to the Inventory movement
 */
public record ServicePartLineRequest(long skuId, BigDecimal quantity, String unitCode, String lotCode,
                                     List<String> serialNumbers, String memo) {
    /** Normalizes optional fields and validates a bounded part request.
     *
     * @throws NullPointerException if a required value is {@code null}
     * @throws IllegalArgumentException if identity, quantity, unit or optional values are invalid
     */
    public ServicePartLineRequest {
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(unitCode, "unitCode");
        unitCode = unitCode.strip().toUpperCase(Locale.ROOT);
        lotCode = optional(lotCode, 60, "lotCode");
        serialNumbers = serialNumbers == null ? List.of()
                : serialNumbers.stream().map(serial -> optionalRequired(serial, 60, "serial number")).toList();
        memo = optional(memo, 240, "memo");
        if (skuId < 1 || quantity.signum() <= 0 || unitCode.isEmpty() || unitCode.length() > 20
                || !unitCode.matches("[A-Z0-9][A-Z0-9._-]*") || serialNumbers.size() > 100
                || serialNumbers.stream().distinct().count() != serialNumbers.size()) {
            throw new IllegalArgumentException("Service part line is invalid or outside its supported bounds.");
        }
    }

    private static String optional(String value, int maximum, String name) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.strip();
        if (normalized.length() > maximum) {
            throw new IllegalArgumentException(name + " exceeds its supported length.");
        }
        return normalized;
    }

    private static String optionalRequired(String value, int maximum, String name) {
        String normalized = value == null ? "" : value.strip();
        if (normalized.isEmpty() || normalized.length() > maximum) {
            throw new IllegalArgumentException(name + " must be nonblank and bounded.");
        }
        return normalized.toUpperCase(Locale.ROOT);
    }
}