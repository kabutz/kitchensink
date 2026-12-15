// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** Illustrative pipeline estimate; it does not post financial transactions. */
public record CrmOpportunity(long id, long entityId, long accountId, String reference, String name,
                             BigDecimal estimatedValue, String currency, LocalDate expectedCloseDate,
                             OpportunityStage stage, Instant createdAt) {}
