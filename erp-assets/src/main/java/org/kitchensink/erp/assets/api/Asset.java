// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Entity-owned asset snapshot linked to Catalog with ledger status derived from capitalization evidence.
 * @param id stable entity-scoped Assets identifier
 * @param entityId owning legal entity
 * @param reference entity-unique fictional asset reference
 * @param catalogSkuId public Catalog SKU identifier
 * @param skuReferenceSnapshot Catalog reference captured at registration
 * @param skuNameSnapshot Catalog name captured at registration
 * @param serialReference optional fictional serial reference
 * @param acquisitionReference external approved-source reference, not verified here
 * @param acquiredOn acquisition date
 * @param inServiceOn operational in-service date, null while draft
 * @param costAmount exact acquisition cost in functional currency
 * @param residualValue exact salvage-value estimate
 * @param usefulLifeMonths useful life in calendar months
 * @param method straight-line or declining balance
 * @param decliningAnnualRate annual percentage for declining balance, null for straight-line
 * @param currency entity functional currency
 * @param costCenterId optional same-entity Accounting cost center
 * @param status operational asset lifecycle
 * @param ledgerStatus derived from immutable capitalization evidence; estimate previews do not affect it
 * @param disposedOn effective month-end disposal date, null until disposed
 * @param disposalProceeds non-posting proceeds estimate, null until disposed
 * @param disposalReference entity-scoped disposal preview reference, null until disposed
 * @param createdAt registration instant
 */
public record Asset(long id, long entityId, String reference, long catalogSkuId,
                    String skuReferenceSnapshot, String skuNameSnapshot, String serialReference,
                    String acquisitionReference, LocalDate acquiredOn, LocalDate inServiceOn,
                    BigDecimal costAmount, BigDecimal residualValue, int usefulLifeMonths,
                    DepreciationMethod method, BigDecimal decliningAnnualRate, String currency,
                    Long costCenterId, AssetStatus status, AssetLedgerStatus ledgerStatus,
                    LocalDate disposedOn, BigDecimal disposalProceeds, String disposalReference,
                    Instant createdAt) {
}