// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.api;

import java.math.BigDecimal;

/**
 * Fictional employee record; contains no government, banking or tax identifiers.
 * @param id stable entity-scoped Workforce identifier
 * @param entityId owning legal entity
 * @param teamId entity-owned team
 * @param reference fictional employee reference
 * @param displayName fictional display label
 * @param hourlyRate exact illustrative rate at four decimal places
 * @param annualLeaveDays annual calendar-year allowance in weekdays
 * @param currency entity functional currency
 * @param active whether the employee can receive new operations records
 */
public record WorkforceEmployee(long id, long entityId, long teamId, String reference, String displayName,
                                BigDecimal hourlyRate, int annualLeaveDays, String currency, boolean active) {
}