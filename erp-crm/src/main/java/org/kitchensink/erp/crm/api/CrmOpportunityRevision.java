// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Immutable prior estimate and expected-close-date snapshot.
 *
 * @param revision one-based sequence number of this saved estimate revision
 * @param estimatedValue estimate in the entity's functional currency before the amendment
 * @param expectedCloseDate expected closing date before the amendment
 * @param changedBy identifier of the local persona that amended the opportunity
 * @param changedAt instant when the prior values were preserved
 */
public record CrmOpportunityRevision(int revision, BigDecimal estimatedValue, LocalDate expectedCloseDate,
                                     String changedBy, Instant changedAt) {}
