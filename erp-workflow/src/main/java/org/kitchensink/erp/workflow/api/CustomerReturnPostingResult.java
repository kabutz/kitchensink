// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Durable Workflow mapping for one inspected customer return and all source-line cost outcomes.
 *
 * @param entityId owning legal entity
 * @param fulfillmentReturnId inspected Fulfillment receipt
 * @param fulfillmentReturnReference Fulfillment receipt reference snapshot
 * @param salesReturnId approved Sales return authorization
 * @param salesReturnReference Sales authorization reference snapshot
 * @param salesOrderId source Sales order
 * @param salesOrderReference Sales order reference snapshot
 * @param destinationBinId destination for restocked goods
 * @param dispositionDate physical disposition and return-journal date
 * @param restockedQuantity quantity returned to on-hand inventory
 * @param scrappedQuantity quantity kept out of on-hand stock
 * @param inventoryValueRestored cumulative-cent carrying value restored by restock effects
 * @param currency entity functional currency
 * @param returnCogsJournalId aggregate Dr Inventory / Cr COGS journal, or null for zero-cent value
 * @param recordedAt immutable instant when Workflow recorded the disposition
 * @param lines exact physical effects and their original shipment COGS evidence
 */
public record CustomerReturnPostingResult(long entityId, long fulfillmentReturnId,
        String fulfillmentReturnReference, long salesReturnId, String salesReturnReference,
        long salesOrderId, String salesOrderReference, long destinationBinId, LocalDate dispositionDate,
        BigDecimal restockedQuantity, BigDecimal scrappedQuantity, BigDecimal inventoryValueRestored,
        String currency, Long returnCogsJournalId, Instant recordedAt,
        List<CustomerReturnPostingLine> lines) {
    /** Validates and snapshots one persisted customer-return disposition. */
    public CustomerReturnPostingResult {
        Objects.requireNonNull(fulfillmentReturnReference, "fulfillmentReturnReference");
        Objects.requireNonNull(salesReturnReference, "salesReturnReference");
        Objects.requireNonNull(salesOrderReference, "salesOrderReference");
        Objects.requireNonNull(dispositionDate, "dispositionDate");
        Objects.requireNonNull(restockedQuantity, "restockedQuantity");
        Objects.requireNonNull(scrappedQuantity, "scrappedQuantity");
        Objects.requireNonNull(inventoryValueRestored, "inventoryValueRestored");
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(recordedAt, "recordedAt");
        Objects.requireNonNull(lines, "lines");
        lines = List.copyOf(lines);
        if (entityId < 1 || fulfillmentReturnId < 1 || fulfillmentReturnReference.isBlank()
                || salesReturnId < 1 || salesReturnReference.isBlank() || salesOrderId < 1
                || salesOrderReference.isBlank() || destinationBinId < 1
                || restockedQuantity.signum() < 0 || restockedQuantity.scale() > 6
                || scrappedQuantity.signum() < 0 || scrappedQuantity.scale() > 6
                || inventoryValueRestored.signum() < 0 || inventoryValueRestored.scale() > 2
                || !currency.matches("[A-Z]{3}")
                || returnCogsJournalId != null && returnCogsJournalId < 1
                || inventoryValueRestored.signum() == 0 && returnCogsJournalId != null
                || inventoryValueRestored.signum() > 0 && returnCogsJournalId == null || lines.isEmpty()) {
            throw new IllegalArgumentException("Persisted customer-return posting result is invalid.");
        }
        BigDecimal restocked = BigDecimal.ZERO;
        BigDecimal scrapped = BigDecimal.ZERO;
        BigDecimal value = BigDecimal.ZERO.setScale(2);
        Set<String> returnLines = new HashSet<>();
        for (int index = 0; index < lines.size(); index++) {
            CustomerReturnPostingLine line = lines.get(index);
            if (line.sequenceNumber() != index + 1 || !line.currency().equals(currency)
                    || !line.movementDate().equals(dispositionDate)
                    || !returnLines.add(line.returnMovementId() + ":" + line.returnMovementLineNumber())) {
                throw new IllegalArgumentException("Customer-return posting lines must be ordered and unique.");
            }
            restocked = restocked.add(line.stockQuantityChange());
            scrapped = scrapped.add(line.quantity().subtract(line.stockQuantityChange()));
            value = value.add(line.stockValueChange());
        }
        if (restocked.compareTo(restockedQuantity) != 0 || scrapped.compareTo(scrappedQuantity) != 0
                || value.compareTo(inventoryValueRestored) != 0) {
            throw new IllegalArgumentException("Customer-return posting lines must reconcile to their totals.");
        }
    }
}