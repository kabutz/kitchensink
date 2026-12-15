// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import java.util.Objects;

/** Caller-supplied evidence that one source lot contributed to a derived lot.
 *
 * @param entityId owning legal entity asserted by the caller
 * @param sourceLotReference source component/input lot reference
 * @param derivedLotReference resulting production/output lot reference
 */
public record QualityLotGenealogyLink(long entityId, String sourceLotReference, String derivedLotReference) {
    /** Validates same-entity, distinct source and derived lot references. */
    public QualityLotGenealogyLink {
        sourceLotReference = reference(sourceLotReference, "sourceLotReference");
        derivedLotReference = reference(derivedLotReference, "derivedLotReference");
        if (entityId < 1 || sourceLotReference.equals(derivedLotReference)) {
            throw new IllegalArgumentException("Lot genealogy link is invalid");
        }
    }

    private static String reference(String value, String name) {
        Objects.requireNonNull(value, name);
        String normalized = value.strip();
        if (normalized.isEmpty() || normalized.length() > 160) {
            throw new IllegalArgumentException("Lot genealogy references must contain 1 to 160 characters");
        }
        return normalized;
    }
}