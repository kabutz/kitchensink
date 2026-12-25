// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.util.Objects;
import org.kitchensink.erp.catalog.api.TrackingPolicy;

/** Exact entity-scoped Catalog identity used to start a production genealogy trace.
 *
 * @param skuId Catalog SKU identity within the owning entity
 * @param trackingPolicy Catalog tracking policy captured for the SKU
 * @param batchCode canonical LOT code; for SERIAL, the optional exact Inventory batch snapshot matching serialCode
 * @param serialCode canonical serial code for SERIAL tracking
 */
public record ProductionLotIdentity(long skuId, TrackingPolicy trackingPolicy, String batchCode, String serialCode) {
    private static final String SERIAL_PATTERN = "[A-Za-z0-9][A-Za-z0-9._-]{0,59}";

    /** Validates an exact Catalog tracking identity without normalizing caller evidence. */
    public ProductionLotIdentity {
        Objects.requireNonNull(trackingPolicy, "trackingPolicy");
        if (skuId < 1) {
            throw new IllegalArgumentException("A positive Catalog SKU identity is required.");
        }
        switch (trackingPolicy) {
            case LOT -> {
                requireCode(batchCode, "A canonical lot code is required.");
                if (serialCode != null) {
                    throw new IllegalArgumentException("A lot identity cannot contain a serial code.");
                }
            }
            case SERIAL -> {
                if (serialCode == null || !serialCode.matches(SERIAL_PATTERN)) {
                    throw new IllegalArgumentException("A canonical serial code is required.");
                }
                if (batchCode != null) {
                    requireCode(batchCode, "A serial batch snapshot must be canonical.");
                    if (!batchCode.equals(serialCode)) {
                        throw new IllegalArgumentException("A serial batch snapshot must match its serial code.");
                    }
                }
            }
            case BULK -> {
                if (batchCode != null || serialCode != null) {
                    throw new IllegalArgumentException("Bulk identity cannot assert a lot or serial code.");
                }
            }
        }
    }

    /** Whether this identity can be followed through physical production movements. */
    public boolean traceable() {
        return trackingPolicy != TrackingPolicy.BULK;
    }

    private static void requireCode(String value, String message) {
        if (value == null || value.isBlank() || !value.equals(value.strip()) || value.length() > 60) {
            throw new IllegalArgumentException(message);
        }
    }
}