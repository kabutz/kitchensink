// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.projects.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Entity-owned project with a CRM customer label captured at creation.
 * @param id stable Projects-owned identifier
 * @param entityId owning legal entity
 * @param reference entity-unique business reference
 * @param name display name
 * @param customerAccountId source CRM account identifier
 * @param customerReference customer reference snapshot
 * @param customerName customer display-name snapshot
 * @param startsOn inclusive planned start date
 * @param endsOn inclusive planned end date
 * @param budgetAmount nonnegative exact two-decimal budget ceiling
 * @param currency entity functional currency
 * @param status current supported project state
 * @param createdAt creation instant
 * @param baselineBudgetAmount immutable original budget ceiling
 * @param baselineEndsOn immutable original inclusive planned end date
 */
public record Project(long id, long entityId, String reference, String name,
                      long customerAccountId, String customerReference, String customerName,
                      LocalDate startsOn, LocalDate endsOn, BigDecimal budgetAmount,
                      String currency, ProjectStatus status, Instant createdAt,
                      BigDecimal baselineBudgetAmount, LocalDate baselineEndsOn) {
}
