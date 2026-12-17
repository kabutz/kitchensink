// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Currency;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Customer-authorized rates or a documented coverage/waiver decision for one Service ticket. */
public record ServiceChargeAuthorizationRequest(String requestKey, String approvalSourceType,
                                                String approvalSourceReference, String approvalSourceRevision,
                                                LocalDate effectiveOn, String approvalEvidenceReference,
                                                long billingAddressId, int billingAddressRevision,
                                                String currency, List<Line> lines) {
    /** Line kinds supported by the Service-owned authorization. */
    public enum LineType { LABOR, PART }

    /** Whether an actual work line may be charged or is covered/waived. */
    public enum Disposition { CHARGEABLE, COVERED, WAIVED }

    /** Basis of a customer-approved charge before the separate tax workflow. */
    public enum PriceBasis { NET, GROSS }

    /** Immutable customer-authorized rate and its source evidence. */
    public record Line(int lineNumber, LineType type, String description, Long catalogSkuId, String unitCode,
                       BigDecimal approvedUnitRate, PriceBasis priceBasis, String rateSourceType,
                       String rateSourceReference, String rateSourceRevision, LocalDate rateEffectiveOn,
                       String taxCategory, Disposition disposition, String dispositionEvidenceReference) {
        /** Normalizes line text and rejects incomplete or contradictory rate/coverage evidence. */
        public Line {
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(description, "description");
            Objects.requireNonNull(unitCode, "unitCode");
            Objects.requireNonNull(approvedUnitRate, "approvedUnitRate");
            Objects.requireNonNull(disposition, "disposition");
            description = required(description, 240, "description");
            unitCode = required(unitCode, 20, "unitCode").toUpperCase(Locale.ROOT);
            rateSourceType = optional(rateSourceType, 40, "rateSourceType");
            rateSourceReference = optional(rateSourceReference, 160, "rateSourceReference");
            rateSourceRevision = optional(rateSourceRevision, 80, "rateSourceRevision");
            taxCategory = optional(taxCategory, 40, "taxCategory");
            dispositionEvidenceReference = optional(dispositionEvidenceReference, 200,
                    "dispositionEvidenceReference");
            if (lineNumber < 1 || lineNumber > 1000 || approvedUnitRate.signum() < 0
                    || approvedUnitRate.precision() > 28 || approvedUnitRate.scale() > 12
                    || (type == LineType.LABOR && (catalogSkuId != null || !"HOUR".equals(unitCode)))
                    || (type == LineType.PART && (catalogSkuId == null || catalogSkuId < 1))) {
                throw invalid();
            }
            if (disposition == Disposition.CHARGEABLE) {
                if (approvedUnitRate.signum() <= 0 || priceBasis == null || rateSourceType == null
                        || rateSourceReference == null || rateSourceRevision == null || rateEffectiveOn == null
                        || taxCategory == null || dispositionEvidenceReference != null) {
                    throw invalid();
                }
            } else if (approvedUnitRate.signum() != 0 || priceBasis != null || rateSourceType != null
                    || rateSourceReference != null || rateSourceRevision != null || rateEffectiveOn != null
                    || taxCategory != null || dispositionEvidenceReference == null) {
                throw invalid();
            }
        }
    }

    /** Copies, sorts and validates the immutable authorization request. */
    public ServiceChargeAuthorizationRequest {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(effectiveOn, "effectiveOn");
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(lines, "lines");
        requestKey = requestKey.strip().toLowerCase(Locale.ROOT);
        approvalSourceType = required(approvalSourceType, 40, "approvalSourceType").toUpperCase(Locale.ROOT);
        approvalSourceReference = required(approvalSourceReference, 160, "approvalSourceReference");
        approvalSourceRevision = required(approvalSourceRevision, 80, "approvalSourceRevision");
        approvalEvidenceReference = required(approvalEvidenceReference, 200, "approvalEvidenceReference");
        currency = currency.strip().toUpperCase(Locale.ROOT);
        if (!requestKey.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
                || !UUID.fromString(requestKey).toString().equals(requestKey)
                || !approvalSourceType.matches("[A-Z][A-Z0-9_]{0,39}")
                || billingAddressId < 1 || billingAddressRevision < 1 || !currency.matches("[A-Z]{3}")
                || lines.isEmpty() || lines.size() > 100) {
            throw invalid();
        }
        try {
            Currency.getInstance(currency);
        } catch (IllegalArgumentException exception) {
            throw invalid();
        }
        lines = lines.stream().map(line -> Objects.requireNonNull(line, "line"))
                .sorted(Comparator.comparingInt(Line::lineNumber)).toList();
        Set<Integer> lineNumbers = new HashSet<>();
        if (lines.stream().anyMatch(line -> !lineNumbers.add(line.lineNumber()))) {
            throw new IllegalArgumentException("Service authorization line numbers must be unique.");
        }
    }

    private static String required(String value, int maximum, String field) {
        String normalized = Objects.requireNonNull(value, field).strip();
        if (normalized.isEmpty() || normalized.length() > maximum) {
            throw invalid();
        }
        return normalized;
    }

    private static String optional(String value, int maximum, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.strip();
        if (normalized.length() > maximum) {
            throw invalid();
        }
        return normalized;
    }

    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException("Service charge authorization is invalid or outside supported bounds.");
    }
}