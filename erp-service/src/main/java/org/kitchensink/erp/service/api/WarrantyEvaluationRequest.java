// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.LocalDate;
import java.util.Locale;
import java.util.Objects;

/** Entity/customer/equipment-scoped request to evaluate one service issue against warranty terms.
 *
 * @param entityId legal entity of the ticket and installed asset
 * @param customerAccountId CRM customer identifier
 * @param skuId Catalog equipment SKU
 * @param serialCode installed serial identity
 * @param ticketOpenedOn calendar date used for warranty eligibility
 * @param issueCode normalized reported issue category
 */
public record WarrantyEvaluationRequest(long entityId, long customerAccountId, long skuId, String serialCode,
                                        LocalDate ticketOpenedOn, String issueCode) {
    /** Creates a scoped, normalized coverage request. */
    public WarrantyEvaluationRequest {
        Objects.requireNonNull(serialCode, "serialCode");
        Objects.requireNonNull(ticketOpenedOn, "ticketOpenedOn");
        Objects.requireNonNull(issueCode, "issueCode");
        serialCode = serialCode.trim();
        issueCode = issueCode.trim().toUpperCase(Locale.ROOT);
        if (entityId < 1 || customerAccountId < 1 || skuId < 1 || serialCode.isEmpty() || issueCode.isEmpty()) {
            throw new IllegalArgumentException("Warranty request identity and issue code are invalid");
        }
    }
}