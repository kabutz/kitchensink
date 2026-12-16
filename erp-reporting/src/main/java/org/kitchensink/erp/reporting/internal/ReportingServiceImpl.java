// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import java.time.LocalDate;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.reporting.api.FinancialDashboard;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Delegates authorized statements to their owning modules within one read snapshot. */
public class ReportingServiceImpl implements ReportingService {
    private final PlatformService platform;
    private final AccountingService accounting;

    /** Creates the service from the public owning-module contracts. */
    public ReportingServiceImpl(PlatformService platform, AccountingService accounting) {
        this.platform = platform;
        this.accounting = accounting;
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

    private static void validateDates(LocalDate startsOn, LocalDate endsOn, LocalDate asOf) {
        if (startsOn == null || endsOn == null || asOf == null
                || startsOn.isAfter(endsOn) || endsOn.isAfter(asOf)) {
            throw new IllegalArgumentException("Choose a valid inclusive reporting date range.");
        }
    }
}