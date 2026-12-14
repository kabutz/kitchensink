// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import org.kitchensink.erp.foundation.api.Money;

/** Exact non-posting labor and parts estimate with an unresolved coverage/charge review status.
 *
 * @param priceEvidenceReference operator-entered source for the input charges
 * @param warrantyCoverage current eligibility result, not a coverage authorization
 * @param reviewStatus required human review before deciding warranty or customer responsibility
 * @param laborHours estimated hours
 * @param laborHourlyCharge operator-entered charge per hour
 * @param laborAmount exact labor extension
 * @param partLines exact Catalog part extensions in line order
 * @param partsAmount exact sum of part extensions
 * @param totalAmount exact labor-plus-parts estimate before tax
 */
public record ServiceEstimatePreview(String priceEvidenceReference, WarrantyCoverageResult warrantyCoverage,
                                     ServiceEstimateReviewStatus reviewStatus, BigDecimal laborHours,
                                     Money laborHourlyCharge, Money laborAmount,
                                     List<ServiceEstimatePartPreview> partLines,
                                     Money partsAmount, Money totalAmount) {
    /** Copies the part lines and validates amount conservation and currency consistency. */
    public ServiceEstimatePreview {
        Objects.requireNonNull(priceEvidenceReference, "priceEvidenceReference");
        Objects.requireNonNull(warrantyCoverage, "warrantyCoverage");
        Objects.requireNonNull(reviewStatus, "reviewStatus");
        Objects.requireNonNull(laborHours, "laborHours");
        Objects.requireNonNull(laborHourlyCharge, "laborHourlyCharge");
        Objects.requireNonNull(laborAmount, "laborAmount");
        Objects.requireNonNull(partLines, "partLines");
        Objects.requireNonNull(partsAmount, "partsAmount");
        Objects.requireNonNull(totalAmount, "totalAmount");
        partLines = List.copyOf(partLines);
        Money calculatedParts = new Money(BigDecimal.ZERO, laborHourlyCharge.currency());
        for (ServiceEstimatePartPreview line : partLines) {
            calculatedParts = calculatedParts.add(line.extendedCharge());
        }
        ServiceEstimateReviewStatus expectedReviewStatus = warrantyCoverage.status() == WarrantyCoverageStatus.COVERED
                ? ServiceEstimateReviewStatus.WARRANTY_REVIEW_REQUIRED
                : ServiceEstimateReviewStatus.CUSTOMER_CHARGE_REVIEW_REQUIRED;
        if (priceEvidenceReference.isBlank() || laborHours.signum() < 0
                || reviewStatus != expectedReviewStatus
                || !laborHourlyCharge.currency().equals(laborAmount.currency())
                || !laborHourlyCharge.currency().equals(partsAmount.currency())
                || !laborHourlyCharge.currency().equals(totalAmount.currency())
                || laborHourlyCharge.amount().multiply(laborHours).compareTo(laborAmount.amount()) != 0
                || calculatedParts.amount().compareTo(partsAmount.amount()) != 0
                || laborAmount.add(partsAmount).amount().compareTo(totalAmount.amount()) != 0) {
            throw new IllegalArgumentException("Service estimate amounts or currencies are inconsistent");
        }
    }
}