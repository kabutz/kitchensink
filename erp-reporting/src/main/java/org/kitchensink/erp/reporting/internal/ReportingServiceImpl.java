// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import java.time.LocalDate;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.risk.api.RiskService;
import org.kitchensink.erp.reporting.api.FinancialDashboard;
import org.kitchensink.erp.reporting.api.InventoryAgingReport;
import org.kitchensink.erp.reporting.api.OverdueBalancesReport;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Delegates authorized reports to their owning modules within one read snapshot. */
public class ReportingServiceImpl implements ReportingService {
    private static final String OVERDUE_LIMITATION_NOTE = "Amounts are producer-reported open balances with no "
            + "currency conversion. Legacy foreign-currency invoices may exist; AR and AP are shown separately "
            + "and are not netted.";
    private final PlatformService platform;
    private final AccountingService accounting;
    private final RiskService risk;

    /** Creates the service from the public owning-module contracts. */
    public ReportingServiceImpl(PlatformService platform, AccountingService accounting, RiskService risk) {
        this.platform = platform;
        this.accounting = accounting;
        this.risk = risk;
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public FinancialDashboard financialDashboard(Actor actor, long entityId,
                                                LocalDate startsOn, LocalDate endsOn,
                                                LocalDate asOf) {
        validateDates(startsOn, endsOn, asOf);
        var entity = platform.legalEntity(actor, entityId);
        var profitAndLoss = accounting.profitAndLoss(actor, entityId, startsOn, endsOn);
        var balanceSheet = accounting.balanceSheet(actor, entityId, asOf);
        return new FinancialDashboard(entity, startsOn, endsOn, asOf, profitAndLoss, balanceSheet);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public InventoryAgingReport inventoryAging(Actor actor, long entityId, LocalDate asOf,
                                               int daysSinceLastMovement) {
        validateInventoryAging(asOf, daysSinceLastMovement);
        var entity = platform.legalEntity(actor, entityId);
        var assessment = risk.obsoleteInventory(actor, entityId, asOf, daysSinceLastMovement);
        return new InventoryAgingReport(entity, assessment);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public OverdueBalancesReport overdueBalances(Actor actor, long entityId, LocalDate asOf) {
        if (asOf == null) {
            throw new IllegalArgumentException("Choose an inclusive aging as-of date.");
        }
        var entity = platform.legalEntity(actor, entityId);
        var balances = risk.overdue(actor, entityId, asOf);
        if (balances == null) {
            throw new IllegalStateException("Risk returned no overdue balance rows.");
        }
        return new OverdueBalancesReport(entity, asOf, balances, OVERDUE_LIMITATION_NOTE);
    }

    private static void validateDates(LocalDate startsOn, LocalDate endsOn, LocalDate asOf) {
        if (startsOn == null || endsOn == null || asOf == null
                || startsOn.isAfter(endsOn) || endsOn.isAfter(asOf)) {
            throw new IllegalArgumentException("Choose a valid inclusive reporting date range.");
        }
    }

    private static void validateInventoryAging(LocalDate asOf, int daysSinceLastMovement) {
        if (asOf == null || daysSinceLastMovement < 0) {
            throw new IllegalArgumentException("Choose an as-of date and a non-negative movement-age threshold.");
        }
    }
}