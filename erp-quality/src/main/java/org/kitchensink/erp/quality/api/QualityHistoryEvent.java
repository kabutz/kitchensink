// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import java.time.Instant;
import java.util.Objects;

/** Immutable lifecycle history entry for a persisted quality record.
 *
 * @param id increasing history identifier
 * @param entityId owning legal entity
 * @param type record category
 * @param recordId quality record identifier
 * @param fromStatus prior status, or {@code null} for the initial creation event
 * @param toStatus status after the recorded event
 * @param note short event explanation
 * @param changedBy local actor identifier
 * @param changedAt event instant
 */
public record QualityHistoryEvent(long id, long entityId, QualityRecordType type, long recordId,
                                  QualityRecordStatus fromStatus, QualityRecordStatus toStatus,
                                  String note, String changedBy, Instant changedAt) {
    /** Validates one immutable lifecycle history event.
     *
     * @param id increasing history identifier
     * @param entityId owning legal entity
     * @param type record category
     * @param recordId quality record identifier
     * @param fromStatus prior status, or {@code null} for creation
     * @param toStatus status after the event
     * @param note short event explanation
     * @param changedBy local actor identifier
     * @param changedAt event instant
     * @throws NullPointerException if {@code type}, {@code toStatus}, or {@code changedAt} is {@code null}
     * @throws IllegalArgumentException if identity, actor or note is invalid
     */
    public QualityHistoryEvent {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(toStatus, "toStatus");
        Objects.requireNonNull(changedAt, "changedAt");
        if (id < 1 || entityId < 1 || recordId < 1 || note == null || note.isBlank()
                || changedBy == null || changedBy.isBlank()) {
            throw new IllegalArgumentException("Quality history identity, actor and note are required.");
        }
    }
}