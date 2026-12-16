// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.time.LocalDate;
import org.kitchensink.erp.accounting.api.FinancialStatement;
import org.kitchensink.erp.platform.api.LegalEntity;

/** Immutable entity-scoped dashboard assembled from the authoritative source statements. */
public record FinancialDashboard(LegalEntity entity, LocalDate startsOn,
                                 LocalDate endsOn, LocalDate asOf,
                                 FinancialStatement profitAndLoss,
                                 FinancialStatement balanceSheet) {}