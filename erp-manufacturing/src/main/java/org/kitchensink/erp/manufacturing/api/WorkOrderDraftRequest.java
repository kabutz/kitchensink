// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/** Complete input and stable retry key for creating a non-released production work-order draft.
 *
 * @param requestKey entity-local idempotency key
 * @param reference entity-local human-readable work-order reference
 * @param skuId Catalog identifier of the finished SKU
 * @param quantity positive planned output quantity in the SKU's Catalog base unit
 * @param requiredOn date used to select the effective BOM revision
 */
public record WorkOrderDraftRequest(String requestKey, String reference, long skuId,
                                    BigDecimal quantity, LocalDate requiredOn) {
    /** Validates stable identifiers and a positive quantity that can be stored exactly. */
    public WorkOrderDraftRequest {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(reference, "reference");
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(requiredOn, "requiredOn");
        requestKey = requestKey.trim();
        reference = reference.trim();
        if (!requestKey.matches("[A-Za-z0-9][A-Za-z0-9._:-]{0,79}")
                || !reference.matches("[A-Za-z0-9][A-Za-z0-9._:-]{0,79}") || skuId < 1
                || quantity.signum() <= 0 || quantity.precision() > 120
                || Math.abs((long) quantity.scale()) > 120) {
            throw new IllegalArgumentException("Work-order draft identity, SKU or quantity is invalid");
        }
    }
}