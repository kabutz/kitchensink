// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.math.BigDecimal;
import java.util.Objects;
import org.kitchensink.erp.foundation.api.Money;

/** Calculates exact warranty-versus-customer candidate amounts without authorizing or posting a charge. */
public final class ServiceCoveredChargeCalculator {
    /** Creates the stateless covered-charge calculation rule. */
    public ServiceCoveredChargeCalculator() {}

    /**
     * Assigns the estimate to the review class implied by the ticket's immutable warranty-eligibility snapshot.
     * {@code COVERED} is a warranty candidate; every other eligibility status is a customer-charge candidate. The
     * result remains provisional and requires human review; no tax, rounding, credit, invoice or journal is made.
     *
     * @param estimate exact labor and parts estimate
     * @return conserved pre-tax candidate amounts in the estimate currency
     * @throws NullPointerException if {@code estimate} is {@code null}
     */
    public ServiceCoveredChargePreview calculate(ServiceEstimatePreview estimate) {
        Objects.requireNonNull(estimate, "estimate");
        Money total = estimate.totalAmount();
        Money zero = new Money(BigDecimal.ZERO, total.currency());
        if (estimate.reviewStatus() == ServiceEstimateReviewStatus.WARRANTY_REVIEW_REQUIRED) {
            return new ServiceCoveredChargePreview(estimate.reviewStatus(), total, total, zero);
        }
        return new ServiceCoveredChargePreview(estimate.reviewStatus(), total, zero, total);
    }
}