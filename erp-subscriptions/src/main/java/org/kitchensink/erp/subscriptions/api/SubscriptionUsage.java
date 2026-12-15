// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.subscriptions.api;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * An idempotently recorded usage reading assigned to one service period.
 *
 * @param id persisted reading ID
 * @param periodStart first service date of the period
 * @param sourceKey caller-supplied retry key
 * @param quantity exact measured quantity
 * @param recordedOn date the reading was entered
 */
public record SubscriptionUsage(long id, LocalDate periodStart, String sourceKey,
                                BigDecimal quantity, LocalDate recordedOn) {
}
