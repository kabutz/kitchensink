// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.api;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Dated supplier delivery, quality and service score with a bounded 1–5 scale. */
public record SupplierRating(long id, long supplierId, String supplierName, LocalDate ratedOn,
                             int deliveryScore, int qualityScore, int serviceScore,
                             BigDecimal weightedScore, String note, long observationCount) {}
