// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.treasury.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** Manual bank charge with GL posting and matchable open amount. */
public record BankCharge(long id, long entityId, long bankAccountId, String reference,
                         String sourceKey, BigDecimal amount, String currency, LocalDate chargeDate,
                         Long journalId, BigDecimal matchedAmount, BankChargeStatus status,
                         Instant createdAt) {}
