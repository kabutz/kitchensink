// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

import java.time.LocalDate;

/**
 * An explicitly configured, entity-owned fiscal year with inclusive date boundaries.
 * The name is a label and does not determine the range.
 * @param id stable fiscal-year identifier
 * @param name unique name within the entity
 * @param startsOn inclusive first date
 * @param endsOn inclusive last date
 */
public record FiscalYear(long id, String name, LocalDate startsOn, LocalDate endsOn) {}