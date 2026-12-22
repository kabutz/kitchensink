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

/** Immutable Workflow mapping between one Procurement return, its linked Payables credit, Inventory issue and journals.
 * Inventory retains its own original-layer allocation details behind {@link #inventoryMovementId()}.
 * @param entityId owning legal entity
 * @param supplierReturnId source Procurement return
 * @param supplierReturnReference return reference snapshot
 * @param creditNoteId linked posted Payables credit
 * @param creditNoteReference credit reference snapshot
 * @param invoiceId posted Payables invoice being credited
 * @param invoiceReference invoice reference snapshot
 * @param procurementReceiptId original Procurement receipt
 * @param receiptLineNumber original Procurement receipt line
 * @param inventoryReceiptId linked posted Inventory receipt
 * @param inventoryMovementId original-layer Inventory supplier-return movement
 * @param sourceBinId Inventory bin associated with the original receipt
 * @param returnedOn immutable Procurement return date and return-journal date
 * @param creditDate immutable Payables credit date and credit-journal date
 * @param returnUnitCode return quantity unit from the original receipt
 * @param returnQuantity Procurement return quantity in its source unit
 * @param baseUnitCode Catalog base unit for Inventory movement quantities
 * @param baseQuantity returned quantity in the Catalog base unit
 * @param currency entity functional currency
 * @param inventoryValueRemoved original receipt carrying value removed from Inventory
 * @param creditNetAmount posted credit net amount
 * @param creditTaxAmount posted credit tax amount
 * @param creditGrossAmount posted credit gross/AP amount
 * @param receiptAccrualJournalId original posted receipt-accrual journal
 * @param invoiceJournalId original posted AP invoice journal
 * @param returnJournalId posted Inventory/receipt-accrual return journal, or {@code null} for a cent-rounded zero-cost partial return
 * @param creditJournalId posted Payables credit journal
 * @param requestHash canonical hash of the source and result mapping
 * @param recordedAt immutable Workflow result-recorded instant
 * @param allocations exact original FIFO source layers and movement-line values
 */
public record SupplierReturnPostingResult(long entityId, long supplierReturnId, String supplierReturnReference,
        long creditNoteId, String creditNoteReference, long invoiceId, String invoiceReference,
        long procurementReceiptId, int receiptLineNumber, long inventoryReceiptId, long inventoryMovementId,
        long sourceBinId,
        LocalDate returnedOn, LocalDate creditDate, String returnUnitCode, BigDecimal returnQuantity,
        String baseUnitCode, BigDecimal baseQuantity, String currency, BigDecimal inventoryValueRemoved,
        BigDecimal creditNetAmount, BigDecimal creditTaxAmount, BigDecimal creditGrossAmount,
        long receiptAccrualJournalId, long invoiceJournalId, Long returnJournalId, long creditJournalId,
        String requestHash, Instant recordedAt, List<SupplierReturnPostingAllocation> allocations) {
    /** Validates and snapshots one persisted supplier-return posting.
     * @throws NullPointerException if a required source or posting value is missing
     * @throws IllegalArgumentException if the mapping identity or amounts do not reconcile
     */
    public SupplierReturnPostingResult {
        Objects.requireNonNull(supplierReturnReference, "supplierReturnReference");
        Objects.requireNonNull(creditNoteReference, "creditNoteReference");
        Objects.requireNonNull(invoiceReference, "invoiceReference");
        Objects.requireNonNull(returnedOn, "returnedOn");
        Objects.requireNonNull(creditDate, "creditDate");
        Objects.requireNonNull(returnUnitCode, "returnUnitCode");
        Objects.requireNonNull(returnQuantity, "returnQuantity");
        Objects.requireNonNull(baseUnitCode, "baseUnitCode");
        Objects.requireNonNull(baseQuantity, "baseQuantity");
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(inventoryValueRemoved, "inventoryValueRemoved");
        Objects.requireNonNull(creditNetAmount, "creditNetAmount");
        Objects.requireNonNull(creditTaxAmount, "creditTaxAmount");
        Objects.requireNonNull(creditGrossAmount, "creditGrossAmount");
        Objects.requireNonNull(requestHash, "requestHash");
        Objects.requireNonNull(recordedAt, "recordedAt");
        allocations = List.copyOf(allocations);
        if (entityId < 1 || supplierReturnId < 1 || creditNoteId < 1 || invoiceId < 1
                || procurementReceiptId < 1 || receiptLineNumber < 1 || inventoryReceiptId < 1 || sourceBinId < 1
                || inventoryMovementId < 1 || receiptAccrualJournalId < 1 || invoiceJournalId < 1
                || returnJournalId != null && returnJournalId < 1 || creditJournalId < 1
                || inventoryValueRemoved.signum() == 0 && returnJournalId != null
                || inventoryValueRemoved.signum() > 0 && returnJournalId == null
                || supplierReturnReference.isBlank()
                || creditNoteReference.isBlank() || invoiceReference.isBlank() || returnUnitCode.isBlank()
                || baseUnitCode.isBlank() || !currency.matches("[A-Z]{3}")
                || returnQuantity.signum() <= 0 || returnQuantity.scale() > 6
                || baseQuantity.signum() <= 0 || baseQuantity.scale() > 6
                || inventoryValueRemoved.signum() < 0 || inventoryValueRemoved.scale() > 2
                || creditNetAmount.signum() < 0 || creditNetAmount.scale() > 2
                || creditTaxAmount.signum() < 0 || creditTaxAmount.scale() > 2
                || creditGrossAmount.signum() < 0 || creditGrossAmount.scale() > 2
                || creditNetAmount.add(creditTaxAmount).compareTo(creditGrossAmount) != 0
                || !requestHash.matches("[0-9a-f]{64}") || allocations.isEmpty()) {
            throw new IllegalArgumentException("Supplier-return posting result is invalid.");
        }
        BigDecimal allocatedQuantity = BigDecimal.ZERO;
        BigDecimal allocatedValue = BigDecimal.ZERO.setScale(2);
        Set<Long> sourceLayers = new HashSet<>();
        Set<Integer> movementLines = new HashSet<>();
        for (int index = 0; index < allocations.size(); index++) {
            SupplierReturnPostingAllocation allocation = allocations.get(index);
            if (allocation.sequenceNumber() != index + 1
                    || !sourceLayers.add(allocation.sourceLayerId())
                    || !movementLines.add(allocation.movementLineNumber())) {
                throw new IllegalArgumentException("Supplier-return allocations must be ordered and unique.");
            }
            allocatedQuantity = allocatedQuantity.add(allocation.quantity());
            allocatedValue = allocatedValue.add(allocation.extendedCost());
        }
        if (allocatedQuantity.compareTo(baseQuantity) != 0 || allocatedValue.compareTo(inventoryValueRemoved) != 0) {
            throw new IllegalArgumentException("Supplier-return layer allocations do not reconcile to the result.");
        }
    }
}