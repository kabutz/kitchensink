// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.math.BigDecimal;
import java.util.Objects;

/** Exact operational order-intake values—not posted revenue—with separate typed adjustment measures.
 * @param submittedOrderCount distinct orders first submitted in the selected date range
 * @param submittedLineCount immutable first-submission lines represented by this group
 * @param submittedOrderNetAmount exact first-submission line net, before tax
 * @param amendmentEventCount distinct typed amendment events in the event-date range
 * @param amendmentNetAmountDelta signed net amount change from those amendments
 * @param customerCancellationEventCount distinct customer-cancellation events in the event-date range
 * @param customerCancellationNetAmountDelta signed net amount change from customer cancellations
 * @param orderCancellationEventCount distinct order-cancellation events in the event-date range
 * @param orderCancellationNetAmountDelta signed net amount change from order cancellations
 */
public record SalesOrderIntakeMetrics(long submittedOrderCount, long submittedLineCount,
        BigDecimal submittedOrderNetAmount, long amendmentEventCount, BigDecimal amendmentNetAmountDelta,
        long customerCancellationEventCount, BigDecimal customerCancellationNetAmountDelta,
        long orderCancellationEventCount, BigDecimal orderCancellationNetAmountDelta) {
    /** Validates non-negative counts and exact amounts.
     * @throws NullPointerException if an amount is missing
     * @throws IllegalArgumentException if counts or first-submission net are invalid
     */
    public SalesOrderIntakeMetrics {
        Objects.requireNonNull(submittedOrderNetAmount, "submittedOrderNetAmount");
        Objects.requireNonNull(amendmentNetAmountDelta, "amendmentNetAmountDelta");
        Objects.requireNonNull(customerCancellationNetAmountDelta, "customerCancellationNetAmountDelta");
        Objects.requireNonNull(orderCancellationNetAmountDelta, "orderCancellationNetAmountDelta");
        if (submittedOrderCount < 0 || submittedLineCount < 0 || submittedOrderNetAmount.signum() < 0
                || amendmentEventCount < 0 || customerCancellationEventCount < 0 || orderCancellationEventCount < 0) {
            throw new IllegalArgumentException("Sales order-intake metrics contain invalid counts or net amounts.");
        }
    }
}