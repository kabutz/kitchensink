// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import java.math.BigDecimal;
import java.util.Objects;

/** Immutable record of one Inventory hold placed or released by a Quality disposition.
 *
 * @param holdId Inventory-owned hold identifier
 * @param holdReference Inventory hold reference
 * @param batchCode lot code, serial or {@code @BULK} that the hold covers
 * @param quantity positive base-unit quantity placed or released by this disposition
 */
public record QualityHoldEffect(long holdId, String holdReference, String batchCode, BigDecimal quantity) {
    /** Validates the immutable effect.
     *
     * @throws NullPointerException if a required value is {@code null}
     * @throws IllegalArgumentException if the identity or quantity is invalid
     */
    public QualityHoldEffect {
        Objects.requireNonNull(holdReference, "holdReference");
        Objects.requireNonNull(batchCode, "batchCode");
        Objects.requireNonNull(quantity, "quantity");
        if (holdId < 1 || holdReference.isBlank() || batchCode.isBlank() || quantity.signum() <= 0) {
            throw new IllegalArgumentException("Quality hold effect is invalid.");
        }
    }
}
