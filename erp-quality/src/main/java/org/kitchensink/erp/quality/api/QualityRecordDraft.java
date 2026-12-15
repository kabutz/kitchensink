// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import java.time.LocalDate;
import java.util.Locale;
import java.util.Objects;

/** Immutable request for opening one nonconformance, CAPA or supplier complaint history record.
 *
 * @param type record category
 * @param reference entity-scoped business reference
 * @param description concise factual description
 * @param sourceReference optional originating receipt, inspection or other caller-owned reference
 * @param parentNonconformanceId required for a CAPA, otherwise {@code null}
 * @param supplierId required same-entity Procurement supplier identifier for a complaint, otherwise {@code null}
 * @param assignedTo required action owner for a CAPA, otherwise {@code null}
 * @param dueOn required target date for a CAPA, otherwise {@code null}
 */
public record QualityRecordDraft(QualityRecordType type, String reference, String description,
                                 String sourceReference, Long parentNonconformanceId, Long supplierId,
                                 String assignedTo, LocalDate dueOn) {
    /** Validates and normalizes a type-specific quality record draft.
     *
     * @param type record category
     * @param reference entity-scoped business reference
     * @param description concise factual description
     * @param sourceReference optional originating reference
     * @param parentNonconformanceId CAPA parent, or {@code null}
     * @param supplierId supplier identifier for complaints, or {@code null}
     * @param assignedTo CAPA owner, or {@code null}
     * @param dueOn CAPA target date, or {@code null}
     * @throws NullPointerException if {@code type} is {@code null}
     * @throws IllegalArgumentException if required values or type-specific fields are invalid
     */
    public QualityRecordDraft {
        Objects.requireNonNull(type, "type");
        reference = code(reference, "reference", 40);
        description = required(description, "description", 1000);
        sourceReference = optional(sourceReference, "sourceReference", 160);
        assignedTo = optional(assignedTo, "assignedTo", 80);
        switch (type) {
            case NONCONFORMANCE -> {
                if (parentNonconformanceId != null || supplierId != null || assignedTo != null || dueOn != null) {
                    throw new IllegalArgumentException("Nonconformances cannot contain CAPA or supplier fields.");
                }
            }
            case CAPA -> {
                if (parentNonconformanceId == null || parentNonconformanceId < 1 || supplierId != null
                        || sourceReference != null || assignedTo == null || dueOn == null) {
                    throw new IllegalArgumentException("A CAPA requires its nonconformance, owner and due date only.");
                }
            }
            case SUPPLIER_COMPLAINT -> {
                if (supplierId == null || supplierId < 1 || parentNonconformanceId != null
                        || assignedTo != null || dueOn != null) {
                    throw new IllegalArgumentException("A supplier complaint requires a positive supplier identifier.");
                }
            }
        }
    }

    private static String code(String value, String name, int maximum) {
        String normalized = value == null ? "" : value.strip().toUpperCase(Locale.ROOT);
        if (normalized.length() > maximum || !normalized.matches("[A-Z0-9][A-Z0-9_-]*")) {
            throw new IllegalArgumentException(name + " must use 1–" + maximum
                    + " uppercase letters, digits, '_' or '-'.");
        }
        return normalized;
    }

    private static String required(String value, String name, int maximum) {
        String normalized = value == null ? "" : value.strip();
        if (normalized.isEmpty() || normalized.length() > maximum) {
            throw new IllegalArgumentException(name + " must contain 1 to " + maximum + " characters.");
        }
        return normalized;
    }

    private static String optional(String value, String name, int maximum) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.strip();
        if (normalized.length() > maximum) {
            throw new IllegalArgumentException(name + " cannot exceed " + maximum + " characters.");
        }
        return normalized;
    }
}