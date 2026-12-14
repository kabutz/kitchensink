// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.util.Objects;
import org.kitchensink.erp.foundation.api.Money;
import org.kitchensink.erp.foundation.api.Quantity;

/** Catalog-backed part and operator-cited unit charge used only in an estimate preview.
 *
 * @param lineNumber stable order within the preview
 * @param skuId entity-owned Catalog SKU identifier
 * @param skuCode Catalog SKU code snapshot
 * @param skuName Catalog SKU name snapshot
 * @param quantity positive amount in the Catalog base unit
 * @param unitCharge operator-entered amount per base unit
 */
public record ServiceEstimatePartRequest(int lineNumber, long skuId, String skuCode, String skuName,
                                         Quantity quantity, Money unitCharge) {
    /** Validates an immutable Catalog part snapshot and its cited unit charge. */
    public ServiceEstimatePartRequest {
        Objects.requireNonNull(skuCode, "skuCode");
        Objects.requireNonNull(skuName, "skuName");
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(unitCharge, "unitCharge");
        skuCode = skuCode.strip();
        skuName = skuName.strip();
        if (lineNumber < 1 || skuId < 1 || skuCode.isEmpty() || skuCode.length() > 80
                || skuName.isEmpty() || skuName.length() > 160 || quantity.amount().signum() <= 0
                || unitCharge.amount().signum() < 0) {
            throw new IllegalArgumentException("Service estimate part line is invalid");
        }
    }
}