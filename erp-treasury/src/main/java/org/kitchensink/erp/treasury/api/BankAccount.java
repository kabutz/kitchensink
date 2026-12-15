// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.treasury.api;

import java.math.BigDecimal;
import java.time.Instant;

/** Simulated bank account; IBAN is fictional and never connects to a real bank. */
public record BankAccount(long id, long entityId, String code, String name, String currency,
                          String ibanSimulated, boolean active, BigDecimal bookBalance,
                          Instant createdAt) {}
