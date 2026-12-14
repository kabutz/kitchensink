// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** Immutable prior estimate and expected-close-date snapshot. */
public record CrmOpportunityRevision(int revision, BigDecimal estimatedValue, LocalDate expectedCloseDate,
                                     String changedBy, Instant changedAt) {}
