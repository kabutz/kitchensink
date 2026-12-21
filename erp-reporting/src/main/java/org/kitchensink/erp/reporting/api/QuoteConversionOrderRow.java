// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** One Sales order created within an accepted quote's observation window.
 * @param orderId entity-scoped Sales order identifier
 * @param reference Sales order reference
 * @param createdAt Sales order creation event instant used by the conversion rule
 * @param orderDate Sales business date, retained separately from its creation instant
 * @param currentStatus current Sales lifecycle status, including later cancellation
 * @param conversionId persisted quote-conversion eligibility identifier
 * @param currency original order currency
 * @param grossAmount original order amount in the stated currency; amounts are not combined
 */
public record QuoteConversionOrderRow(long orderId, String reference, Instant createdAt, LocalDate orderDate,
                                      String currentStatus, Long conversionId, String currency,
                                      BigDecimal grossAmount) {}