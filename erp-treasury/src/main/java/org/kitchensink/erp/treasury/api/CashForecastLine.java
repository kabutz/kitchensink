// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.treasury.api;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One illustrative forecast movement from AR, AP or opening. */
public record CashForecastLine(LocalDate date, String sourceType, String reference,
                               BigDecimal amount, String note) {}
