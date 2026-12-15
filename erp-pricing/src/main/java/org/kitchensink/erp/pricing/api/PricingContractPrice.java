// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.pricing.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** Immutable account/SKU/date-scoped negotiated price and its public CRM/Catalog snapshots. */
public record PricingContractPrice(long id, long entityId, long accountId, String accountReference,
                                   String accountName, long skuId, String sku, String skuName,
                                   BigDecimal unitPrice, LocalDate startsOn, LocalDate endsOn,
                                   String createdBy, Instant createdAt) {}
