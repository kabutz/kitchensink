// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.api;

import java.math.BigDecimal;

/**
 * Immutable fictional employee calculation line in a simulated payroll register.
 * @param runId owning simulated payroll run
 * @param employeeId entity-owned employee
 * @param employeeReference fictional employee reference snapshot
 * @param hours approved time summed for the monthly period
 * @param hourlyRate exact illustrative employee rate
 * @param grossAmount hours times rate rounded HALF_UP to cents
 * @param illustrativeWithholding gross times 10 percent rounded HALF_UP to cents
 * @param netAmount gross less illustrative withholding
 * @param currency entity functional currency
 */
public record WorkforcePayrollLine(long runId, long employeeId, String employeeReference,
                                   BigDecimal hours, BigDecimal hourlyRate, BigDecimal grossAmount,
                                   BigDecimal illustrativeWithholding, BigDecimal netAmount, String currency) {
}