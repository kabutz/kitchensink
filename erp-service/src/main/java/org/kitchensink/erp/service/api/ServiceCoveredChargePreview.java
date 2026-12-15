// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.util.Objects;
import org.kitchensink.erp.foundation.api.Money;

/** Exact candidate allocation of an estimate to warranty review or customer-charge review.
 *
 * @param reviewStatus required human review before deciding responsibility
 * @param estimateTotal pre-tax labor and parts estimate
 * @param warrantyCoveredCandidateAmount amount proposed for warranty review
 * @param customerChargeCandidateAmount amount proposed for customer-charge review
 */
public record ServiceCoveredChargePreview(ServiceEstimateReviewStatus reviewStatus, Money estimateTotal,
                                          Money warrantyCoveredCandidateAmount,
                                          Money customerChargeCandidateAmount) {
    /** Validates an exact, non-posting candidate allocation.
     *
     * @param reviewStatus required human review before deciding responsibility
     * @param estimateTotal pre-tax labor and parts estimate
     * @param warrantyCoveredCandidateAmount amount proposed for warranty review
     * @param customerChargeCandidateAmount amount proposed for customer-charge review
     * @throws NullPointerException if a required value is {@code null}
     * @throws IllegalArgumentException if currencies, totals or review allocation are inconsistent
     */
    public ServiceCoveredChargePreview {
        Objects.requireNonNull(reviewStatus, "reviewStatus");
        Objects.requireNonNull(estimateTotal, "estimateTotal");
        Objects.requireNonNull(warrantyCoveredCandidateAmount, "warrantyCoveredCandidateAmount");
        Objects.requireNonNull(customerChargeCandidateAmount, "customerChargeCandidateAmount");
        boolean warrantyReview = reviewStatus == ServiceEstimateReviewStatus.WARRANTY_REVIEW_REQUIRED;
        if (!estimateTotal.currency().equals(warrantyCoveredCandidateAmount.currency())
                || !estimateTotal.currency().equals(customerChargeCandidateAmount.currency())
                || estimateTotal.amount().signum() < 0
                || warrantyCoveredCandidateAmount.amount().signum() < 0
                || customerChargeCandidateAmount.amount().signum() < 0
                || warrantyCoveredCandidateAmount.add(customerChargeCandidateAmount).amount()
                .compareTo(estimateTotal.amount()) != 0
                || (warrantyReview && (warrantyCoveredCandidateAmount.amount().compareTo(estimateTotal.amount()) != 0
                || customerChargeCandidateAmount.amount().signum() != 0))
                || (!warrantyReview && (warrantyCoveredCandidateAmount.amount().signum() != 0
                || customerChargeCandidateAmount.amount().compareTo(estimateTotal.amount()) != 0))) {
            throw new IllegalArgumentException("Service covered-charge candidates do not conserve the estimate.");
        }
    }
}