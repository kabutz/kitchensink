// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.util.Objects;
import org.kitchensink.erp.foundation.api.Money;

/** Immutable estimated extension for one Catalog part line.
 *
 * @param part source Catalog and operator-price snapshot
 * @param extendedCharge exact quantity-times-unit-charge amount, without rounding
 */
public record ServiceEstimatePartPreview(ServiceEstimatePartRequest part, Money extendedCharge) {
    /** Validates the input/output line currencies and positive amount. */
    public ServiceEstimatePartPreview {
        Objects.requireNonNull(part, "part");
        Objects.requireNonNull(extendedCharge, "extendedCharge");
        if (!part.unitCharge().currency().equals(extendedCharge.currency())
                || extendedCharge.amount().signum() < 0
                || part.unitCharge().multiply(part.quantity().amount()).amount()
                .compareTo(extendedCharge.amount()) != 0) {
            throw new IllegalArgumentException("Service estimate part extension is inconsistent");
        }
    }
}