// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Illustrative pipeline estimate; it does not post financial transactions.
 *
 * @param id generated identifier for this opportunity
 * @param entityId identifier of the legal entity that owns the opportunity
 * @param accountId identifier of the CRM account associated with this pipeline estimate
 * @param reference stable reference that is unique among opportunities in the entity
 * @param name display name used to identify the opportunity
 * @param estimatedValue nonnegative estimate in the entity's functional currency, with at most two decimals
 * @param currency ISO currency code of the entity's functional currency
 * @param expectedCloseDate required expected closing date
 * @param stage current pipeline stage; new opportunities start at {@link OpportunityStage#PROSPECTING}
 * @param createdAt instant when the opportunity was created
 */
public record CrmOpportunity(long id, long entityId, long accountId, String reference, String name,
                             BigDecimal estimatedValue, String currency, LocalDate expectedCloseDate,
                             OpportunityStage stage, Instant createdAt) {}
