// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.treasury.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** Transfer between simulated bank accounts with optional FX difference journal. */
public record BankTransfer(long id, long entityId, String reference, String sourceKey,
                           long fromBankAccountId, long toBankAccountId,
                           BigDecimal fromAmount, BigDecimal toAmount,
                           String fromCurrency, String toCurrency,
                           BigDecimal functionalFrom, BigDecimal functionalTo,
                           BigDecimal fxDifference, Long fxJournalId, LocalDate transferDate,
                           Instant createdAt) {}
