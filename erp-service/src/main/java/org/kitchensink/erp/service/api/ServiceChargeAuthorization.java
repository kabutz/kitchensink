// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/** Immutable Service approval, ticket/customer binding and CRM bill-to snapshot. */
public record ServiceChargeAuthorization(long id, long entityId, long ticketId, long customerAccountId,
                                         String requestKey, String approvalSourceType,
                                         String approvalSourceReference, String approvalSourceRevision,
                                         LocalDate effectiveOn, String approvalEvidenceReference,
                                         BillTo billTo, String currency, String approvedBy, Instant approvedAt,
                                         List<ServiceChargeAuthorizationRequest.Line> lines) {
    /** Immutable revisioned CRM billing address copied at authorization time. */
    public record BillTo(long addressId, int revision, String line1, String line2, String city,
                         String region, String postalCode, String countryCode) {
        /** Checks the stored postal snapshot. */
        public BillTo {
            Objects.requireNonNull(line1, "line1");
            Objects.requireNonNull(line2, "line2");
            Objects.requireNonNull(city, "city");
            Objects.requireNonNull(region, "region");
            Objects.requireNonNull(postalCode, "postalCode");
            Objects.requireNonNull(countryCode, "countryCode");
            if (addressId < 1 || revision < 1 || line1.isBlank() || city.isBlank() || postalCode.isBlank()
                    || !countryCode.matches("[A-Z]{2}")) {
                throw new IllegalArgumentException("Service billing address snapshot is invalid.");
            }
        }
    }

    /** Defensively copies the approved line snapshots. */
    public ServiceChargeAuthorization {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(approvalSourceType, "approvalSourceType");
        Objects.requireNonNull(approvalSourceReference, "approvalSourceReference");
        Objects.requireNonNull(approvalSourceRevision, "approvalSourceRevision");
        Objects.requireNonNull(effectiveOn, "effectiveOn");
        Objects.requireNonNull(approvalEvidenceReference, "approvalEvidenceReference");
        Objects.requireNonNull(billTo, "billTo");
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(approvedBy, "approvedBy");
        Objects.requireNonNull(approvedAt, "approvedAt");
        Objects.requireNonNull(lines, "lines");
        lines = List.copyOf(lines);
        if (id < 1 || entityId < 1 || ticketId < 1 || customerAccountId < 1 || lines.isEmpty()
                || approvedBy.isBlank()) {
            throw new IllegalArgumentException("Service charge authorization snapshot is incomplete.");
        }
    }
}