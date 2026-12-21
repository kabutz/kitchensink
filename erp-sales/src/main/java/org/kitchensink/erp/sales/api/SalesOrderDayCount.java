// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

import java.time.LocalDate;

/**
 * Number of eligible Sales orders placed on one business date.
 * @param day calendar date used by the order documents
 * @param orderCount number of orders placed on that date
 */
public record SalesOrderDayCount(LocalDate day, long orderCount) {
}