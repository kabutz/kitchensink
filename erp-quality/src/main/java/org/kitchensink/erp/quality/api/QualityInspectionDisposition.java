// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/** Immutable, persisted Quality disposition event and the Inventory holds it changed.
 *
 * @param id stable disposition identifier
 * @param entityId owning legal entity
 * @param planId inspection plan
 * @param dispositionNumber increasing plan-local order
 * @param requestKey canonical retry key
 * @param type quarantine or release
 * @param quantity total base-unit quantity held or released by this event
 * @param evidenceReference operator-supplied decision evidence
 * @param note decision rationale
 * @param recordedBy local administrator
 * @param recordedAt event instant
 * @param effects per-hold results, retained so an exact retry replays the original result
 */
public record QualityInspectionDisposition(long id, long entityId, long planId, int dispositionNumber,
                                           String requestKey, QualityDispositionType type, BigDecimal quantity,
                                           String evidenceReference, String note, String recordedBy,
                                           Instant recordedAt, List<QualityHoldEffect> effects) {
    /** Validates identity and defensively copies the effects.
     *
     * @throws NullPointerException if a required value is {@code null}
     * @throws IllegalArgumentException if identity, quantity or effects are inconsistent
     */
    public QualityInspectionDisposition {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(evidenceReference, "evidenceReference");
        Objects.requireNonNull(note, "note");
        Objects.requireNonNull(recordedBy, "recordedBy");
        Objects.requireNonNull(recordedAt, "recordedAt");
        effects = List.copyOf(effects);
        BigDecimal total = effects.stream().map(QualityHoldEffect::quantity).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (id < 1 || entityId < 1 || planId < 1 || dispositionNumber < 1 || requestKey.isBlank()
                || quantity.signum() <= 0 || effects.isEmpty() || total.compareTo(quantity) != 0
                || evidenceReference.isBlank() || note.isBlank() || recordedBy.isBlank()) {
            throw new IllegalArgumentException("Quality disposition identity or effects are inconsistent.");
        }
    }
}
