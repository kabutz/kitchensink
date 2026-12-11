// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Non-posting monthly payroll calculation snapshot with explicit illustrative withholding.
 * @param id stable entity-scoped Workforce identifier
 * @param entityId owning legal entity
 * @param periodStartsOn first date of the month
 * @param periodEndsOn final date of the month
 * @param grossAmount rounded sum of employee gross calculation lines
 * @param illustrativeWithholding rounded example withholding, not tax
 * @param netAmount gross less illustrative withholding
 * @param currency entity functional currency
 * @param employeeCount number of employee lines
 * @param status draft or approved simulation state
 * @param idempotencyKey monthly preview replay key
 * @param approvedBy approving administrator, null while draft
 * @param createdAt preview creation instant
 */
public record WorkforcePayrollRun(long id, long entityId, LocalDate periodStartsOn, LocalDate periodEndsOn,
                                  BigDecimal grossAmount, BigDecimal illustrativeWithholding,
                                  BigDecimal netAmount, String currency, int employeeCount,
                                  WorkforcePayrollStatus status, String idempotencyKey,
                                  String approvedBy, Instant createdAt) {
}