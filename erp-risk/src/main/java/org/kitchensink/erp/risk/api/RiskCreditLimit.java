// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.api;

import java.math.BigDecimal;
import java.time.Instant;

/** Optional credit limit stored in the risk module per CRM account. */
public record RiskCreditLimit(long id, long entityId, long crmAccountId, String currency,
                              BigDecimal creditLimit, String updatedBy, Instant updatedAt) {}
