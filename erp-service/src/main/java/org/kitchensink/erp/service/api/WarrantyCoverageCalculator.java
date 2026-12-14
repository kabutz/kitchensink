// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.util.Objects;

/** Pure, entity/customer/equipment-scoped inclusive warranty eligibility calculation. */
public final class WarrantyCoverageCalculator {
    /** Creates a stateless warranty coverage calculator. */
    public WarrantyCoverageCalculator() {
    }

    /**
     * Evaluates issue-date coverage and exclusions against an immutable installed-asset snapshot.
     *
     * <p>Entity, CRM account, Catalog SKU and serial identity must match exactly. Date precedence is before
     * start, after inclusive expiry, active-term excluded issue, then covered. The result does not determine
     * warranty cost, ticket state, labor/parts billing or whether a source shipment was actually delivered.</p>
     *
     * @param asset installed-asset warranty snapshot
     * @param request service ticket/equipment/issue snapshot
     * @return date- and exclusion-based coverage classification with source document references
     * @throws IllegalArgumentException if asset/ticket ownership or equipment identity differs
     * @throws NullPointerException if an input is null
     */
    public WarrantyCoverageResult evaluate(InstalledAssetSnapshot asset, WarrantyEvaluationRequest request) {
        Objects.requireNonNull(asset, "asset");
        Objects.requireNonNull(request, "request");
        if (asset.entityId() != request.entityId() || asset.customerAccountId() != request.customerAccountId()
                || asset.skuId() != request.skuId() || !asset.serialCode().equals(request.serialCode())) {
            throw new IllegalArgumentException("Ticket entity, customer, SKU and serial must match the installed asset");
        }
        WarrantyCoverageStatus status;
        if (request.ticketOpenedOn().isBefore(asset.coverageStartsOn())) {
            status = WarrantyCoverageStatus.NOT_YET_ACTIVE;
        } else if (request.ticketOpenedOn().isAfter(asset.coverageEndsOnInclusive())) {
            status = WarrantyCoverageStatus.EXPIRED;
        } else if (asset.excludedIssueCodes().contains(request.issueCode())) {
            status = WarrantyCoverageStatus.EXCLUDED;
        } else {
            status = WarrantyCoverageStatus.COVERED;
        }
        return new WarrantyCoverageResult(status, asset.sourceSalesOrderId(), asset.sourceShipmentId(),
                asset.serialCode(), request.issueCode(), request.ticketOpenedOn(), asset.coverageStartsOn(),
                asset.coverageEndsOnInclusive());
    }
}