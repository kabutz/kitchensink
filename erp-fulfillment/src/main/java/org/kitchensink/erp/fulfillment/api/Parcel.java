// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.api;

import java.math.BigDecimal;
import java.util.List;

/** Historical package dimensions and the picked goods packed inside it. */
public record Parcel(long id, String reference, String packaging, BigDecimal weightKg,
                     BigDecimal lengthCm, BigDecimal widthCm, BigDecimal heightCm,
                     List<ParcelLine> lines) {
    /** Defensively copies parcel contents.
     * @param id parcel identifier
     * @param reference shipment-unique parcel reference
     * @param packaging packaging type snapshot
     * @param weightKg gross parcel weight in kilograms
     * @param lengthCm outer length in centimetres
     * @param widthCm outer width in centimetres
     * @param heightCm outer height in centimetres
     * @param lines packed product quantities
     */
    public Parcel {
        lines = List.copyOf(lines);
    }
}
