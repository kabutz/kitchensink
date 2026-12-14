// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

import java.time.LocalDate;

/**
 * An entity-owned inclusive fiscal date range.
 * @param id stable period identifier
 * @param name unique name within the entity
 * @param startsOn inclusive first date
 * @param endsOn inclusive last date
 * @param closed whether the period is closed
 */
public record FiscalPeriod(long id, String name, LocalDate startsOn, LocalDate endsOn, boolean closed) {}
