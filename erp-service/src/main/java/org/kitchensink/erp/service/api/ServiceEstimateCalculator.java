// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Objects;
import org.kitchensink.erp.foundation.api.Money;

/** Calculates exact pre-tax estimate amounts without persisting or posting any business effect. */
public final class ServiceEstimateCalculator {
    /** Creates the stateless estimate calculation rule. */
    public ServiceEstimateCalculator() {}

    /** Calculates exact labor/part amounts and a review classification from warranty eligibility.
     *
     * <p>Formula: labor amount = hourly charge × hours; part extension = unit charge × quantity;
     * total = labor amount + all part extensions. No rounding, tax, inventory or billing decision is applied.</p>
     *
     * @param request evidence-referenced inputs and current warranty eligibility
     * @return immutable amount breakdown requiring coverage or customer-charge review
     * @throws NullPointerException if request is null
     * @throws IllegalArgumentException if currencies differ
     */
    public ServiceEstimatePreview calculate(ServiceEstimateRequest request) {
        Objects.requireNonNull(request, "request");
        Money hourlyCharge = request.laborHourlyCharge();
        Money laborAmount = hourlyCharge.multiply(request.laborHours());
        Money partsAmount = new Money(BigDecimal.ZERO, hourlyCharge.currency());
        ArrayList<ServiceEstimatePartPreview> partLines = new ArrayList<>();
        for (ServiceEstimatePartRequest part : request.parts()) {
            if (!hourlyCharge.currency().equals(part.unitCharge().currency())) {
                throw new IllegalArgumentException("Service estimate charges must use one entity currency");
            }
            Money extended = part.unitCharge().multiply(part.quantity().amount());
            ServiceEstimatePartPreview preview = new ServiceEstimatePartPreview(part, extended);
            partLines.add(preview);
            partsAmount = partsAmount.add(extended);
        }
        Money totalAmount = laborAmount.add(partsAmount);
        ServiceEstimateReviewStatus reviewStatus = request.warrantyCoverage().status() == WarrantyCoverageStatus.COVERED
                ? ServiceEstimateReviewStatus.WARRANTY_REVIEW_REQUIRED
                : ServiceEstimateReviewStatus.CUSTOMER_CHARGE_REVIEW_REQUIRED;
        return new ServiceEstimatePreview(request.priceEvidenceReference(), request.warrantyCoverage(), reviewStatus,
                request.laborHours(), hourlyCharge, laborAmount, partLines, partsAmount, totalAmount);
    }
}