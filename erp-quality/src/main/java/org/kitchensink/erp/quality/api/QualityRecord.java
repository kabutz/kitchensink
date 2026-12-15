// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

/** Persisted quality record with type-specific caller references and current lifecycle state.
 *
 * @param id stable record identifier
 * @param entityId owning legal entity
 * @param type record category
 * @param reference entity-scoped business reference
 * @param description factual description captured at creation
 * @param sourceReference optional originating receipt, inspection or other caller-owned reference
 * @param parentNonconformanceId parent identifier for a CAPA
 * @param supplierId Procurement supplier identifier captured for a complaint
 * @param assignedTo action owner for a CAPA
 * @param dueOn target date for a CAPA
 * @param status current lifecycle status
 * @param createdAt creation instant
 * @param updatedAt last lifecycle-change instant
 */
public record QualityRecord(long id, long entityId, QualityRecordType type, String reference, String description,
                            String sourceReference, Long parentNonconformanceId, Long supplierId,
                            String assignedTo, LocalDate dueOn, QualityRecordStatus status,
                            Instant createdAt, Instant updatedAt) {
    /** Validates the immutable persisted record returned by the service.
     *
     * @param id stable record identifier
     * @param entityId owning legal entity
     * @param type record category
     * @param reference entity-scoped business reference
     * @param description factual description
     * @param sourceReference originating reference
     * @param parentNonconformanceId CAPA parent
     * @param supplierId supplier reference for a complaint
     * @param assignedTo CAPA owner
     * @param dueOn CAPA target date
     * @param status current lifecycle status
     * @param createdAt creation instant
     * @param updatedAt last lifecycle-change instant
     * @throws NullPointerException if {@code type}, {@code status}, or a timestamp is {@code null}
     * @throws IllegalArgumentException if record identity or type-specific fields are invalid
     */
    public QualityRecord {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(updatedAt, "updatedAt");
        if (id < 1 || entityId < 1 || reference == null || reference.isBlank()
                || description == null || description.isBlank()) {
            throw new IllegalArgumentException("Quality record identity and description are required.");
        }
        switch (type) {
            case NONCONFORMANCE -> {
                if (parentNonconformanceId != null || supplierId != null || assignedTo != null || dueOn != null) {
                    throw new IllegalArgumentException("Nonconformances cannot contain CAPA or supplier fields.");
                }
            }
            case CAPA -> {
                if (parentNonconformanceId == null || parentNonconformanceId < 1 || supplierId != null
                        || sourceReference != null || assignedTo == null || assignedTo.isBlank() || dueOn == null) {
                    throw new IllegalArgumentException("CAPA records require their parent, owner and due date only.");
                }
            }
            case SUPPLIER_COMPLAINT -> {
                if (supplierId == null || supplierId < 1 || parentNonconformanceId != null
                        || assignedTo != null || dueOn != null) {
                    throw new IllegalArgumentException("Supplier complaint records require a supplier identifier.");
                }
            }
        }
    }
}