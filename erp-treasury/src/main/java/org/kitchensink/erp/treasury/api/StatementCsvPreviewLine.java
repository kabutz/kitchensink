// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.treasury.api;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One parsed CSV row in a non-persisting statement preview. */
public record StatementCsvPreviewLine(int lineNumber, LocalDate bookingDate, LocalDate valueDate,
                                      BigDecimal amount, String currency, String counterparty,
                                      String reference, String externalId) {}
