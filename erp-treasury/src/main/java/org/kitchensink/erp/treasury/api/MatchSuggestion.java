// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.treasury.api;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Suggested open item for a statement line (amount/currency/date/reference heuristics). */
public record MatchSuggestion(MatchTargetType type, long id, String reference, String currency,
                              BigDecimal amount, LocalDate date, String reason) {}
