// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.kitchensink.erp.foundation.api.Money;

/** Evidence-referenced inputs for a non-persisting, pre-tax Service estimate preview.
 *
 * @param priceEvidenceReference operator-entered source for the labor and part charges
 * @param warrantyCoverage current warranty eligibility result for this ticket
 * @param laborHours non-negative estimated labor time in hours
 * @param laborHourlyCharge non-negative operator-entered charge per labor hour
 * @param parts Catalog-backed part rows; each line number must be unique
 */
public record ServiceEstimateRequest(String priceEvidenceReference, WarrantyCoverageResult warrantyCoverage,
                                     BigDecimal laborHours, Money laborHourlyCharge,
                                     List<ServiceEstimatePartRequest> parts) {
    /** Copies and validates all charge and warranty inputs without rounding. */
    public ServiceEstimateRequest {
        Objects.requireNonNull(priceEvidenceReference, "priceEvidenceReference");
        Objects.requireNonNull(warrantyCoverage, "warrantyCoverage");
        Objects.requireNonNull(laborHours, "laborHours");
        Objects.requireNonNull(laborHourlyCharge, "laborHourlyCharge");
        Objects.requireNonNull(parts, "parts");
        priceEvidenceReference = priceEvidenceReference.strip();
        if (parts.size() > 100) {
            throw new IllegalArgumentException("Service estimate request is invalid or outside its supported bounds");
        }
        for (ServiceEstimatePartRequest part : parts) {
            Objects.requireNonNull(part, "part");
        }
        parts = parts.stream().sorted(Comparator.comparingInt(ServiceEstimatePartRequest::lineNumber))
                .toList();
        Set<Integer> lineNumbers = new HashSet<>();
        for (ServiceEstimatePartRequest part : parts) {
            if (!lineNumbers.add(part.lineNumber())) {
                throw new IllegalArgumentException("Service estimate part line numbers must be unique");
            }
        }
        if (priceEvidenceReference.isEmpty() || priceEvidenceReference.length() > 160
                || laborHours.signum() < 0 || laborHours.compareTo(new BigDecimal("10000")) > 0
                || laborHourlyCharge.amount().signum() < 0 || (laborHours.signum() == 0 && parts.isEmpty())) {
            throw new IllegalArgumentException("Service estimate request is invalid or outside its supported bounds");
        }
    }
}