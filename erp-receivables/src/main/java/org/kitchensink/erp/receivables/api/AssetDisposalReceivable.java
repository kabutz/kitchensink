// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Immutable view of an asset-disposal receivable. The Receivables invoice ID is the stable evidence ID.
 *
 * @param invoiceId evidence identifier (the Receivables invoice ID)
 * @param entityId owning legal entity
 * @param reference invoice reference
 * @param sourceKey entity-scoped idempotency key
 * @param confirmedDisposalId confirmed Assets disposal identifier asserted by the administrator
 * @param buyerObligationReference administrator-entered supporting-document reference
 * @param crmAccountId customer account
 * @param accountReference customer reference snapshot
 * @param accountName customer name snapshot
 * @param currency entity functional currency
 * @param effectiveDate disposal date and Pricing tax-rule date
 * @param taxCategory Pricing tax category snapshot
 * @param taxRate tax rate percent snapshot
 * @param netProceeds tax-exclusive proceeds credited to asset-disposal clearing
 * @param taxAmount output tax
 * @param grossAmount amount the buyer owes
 * @param openBalance unpaid amount of a posted invoice
 * @param status derived lifecycle and settlement status
 * @param journalId posting journal, or null before posting
 * @param assertedBy actor who asserted the buyer obligation
 * @param assertedAt time of the assertion
 */
public record AssetDisposalReceivable(long invoiceId, long entityId, String reference, String sourceKey,
                                      long confirmedDisposalId, String buyerObligationReference,
                                      long crmAccountId, String accountReference, String accountName,
                                      String currency, LocalDate effectiveDate, String taxCategory,
                                      BigDecimal taxRate, BigDecimal netProceeds, BigDecimal taxAmount,
                                      BigDecimal grossAmount, BigDecimal openBalance,
                                      AssetDisposalReceivableStatus status, Long journalId,
                                      String assertedBy, Instant assertedAt) {
}
