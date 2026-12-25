// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import java.util.Objects;

/** Exact Catalog SKU and physical lot/serial identity used as a recall root.
 *
 * @param skuId entity-owned Catalog SKU identifier
 * @param trackingType LOT or SERIAL; BULK identities are not traceable
 * @param batchCode canonical Inventory batch snapshot, null only when a serial has no batch snapshot
 * @param serialCode canonical serial for SERIAL tracking
 */
public record QualityRecallSourceIdentity(long skuId, QualityRecallIdentityType trackingType,
                                          String batchCode, String serialCode) {
    private static final String SERIAL_PATTERN = "[A-Za-z0-9][A-Za-z0-9._-]{0,59}";

    /** Validates an exact traceable identity without normalizing caller-supplied codes. */
    public QualityRecallSourceIdentity {
        Objects.requireNonNull(trackingType, "trackingType");
        if (skuId < 1) {
            throw new IllegalArgumentException("A positive recall source SKU is required.");
        }
        if (trackingType == QualityRecallIdentityType.LOT) {
            requireCode(batchCode, "A canonical lot code is required.");
            if (serialCode != null) {
                throw new IllegalArgumentException("A lot identity cannot contain a serial code.");
            }
        } else {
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
    }

    private static void requireCode(String value, String message) {
        if (value == null || value.isBlank() || !value.equals(value.strip()) || value.length() > 60) {
            throw new IllegalArgumentException(message);
        }
    }
}