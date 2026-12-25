// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.kitchensink.erp.foundation.api.Actor;

/** Entity-scoped inventory operations; all quantities are persisted in the SKU's base unit.
 * Caller document/reservation references are normalized business codes of up to 20 characters.
 * Generated movement references may include source prefixes or event suffixes, up to 40 characters.
 */
public interface InventoryService {
    /** Creates a warehouse, optionally linked to an active Platform location. */
    long createWarehouse(Actor actor, long entityId, String code, String name, Long platformLocationId);
    /** Lists warehouses in stable reference order. */
    List<InventoryWarehouse> warehouses(Actor actor, long entityId);
    /** Changes warehouse availability without changing historic movements. */
    void setWarehouseActive(Actor actor, long entityId, long warehouseId, boolean active);
    /** Creates a bin in a warehouse. */
    long createBin(Actor actor, long entityId, long warehouseId, String code, String name);
    /** Lists bins in stable warehouse/reference order. */
    List<InventoryBin> bins(Actor actor, long entityId);
    /** Changes bin availability; stock remains visible in inactive bins. */
    void setBinActive(Actor actor, long entityId, long binId, boolean active);

    /** Creates a receipt draft; inventory changes only when it is posted.
     * A SKU/serial identity must be unique across all lines; duplicate normalized serials reject
     * the entire draft before persistence. Distinct SKUs may use identical serial text.
     */
    long createReceipt(Actor actor, long entityId, String reference, long binId, LocalDate date,
                       String description, List<StockItemRequest> lines);
    /** Reads one receipt with immutable SKU, quantity and cost snapshots. */
    InventoryReceipt receipt(Actor actor, long entityId, long receiptId);
    /** Searches receipt documents by reference, description or SKU, with an optional lifecycle filter. */
    InventoryPage<InventoryReceipt> searchReceipts(Actor actor, long entityId, String text, String status,
                                                    int page, int size);
    /**
     * Posts a draft receipt, creating batch balances, FIFO layers and movement history atomically.
     * Repeating a successfully posted receipt returns its original movement identifier without
     * changing stock, cost layers or audit history. Cancelled receipts cannot be posted.
     * This physical-stock operation joins the caller transaction and writes no accounting journal.
     * New posting rechecks active destination storage and ACTIVE Catalog SKUs. Rejected drafts
     * have no physical effects; historical successful retries remain valid after deactivation.
     *
     * @param actor local administrator with access to the entity
     * @param entityId owning legal entity
     * @param receiptId immutable receipt identifier within that entity
     * @return the stable inventory movement identifier, including on retries
     * @throws IllegalArgumentException if the receipt is missing, cancelled, or repeats a SKU/serial identity
     * @throws SecurityException if the actor cannot change inventory
     * @throws IllegalStateException if a posted receipt has no corresponding movement
     */
    long postReceipt(Actor actor, long entityId, long receiptId);
    /** Cancels an unposted receipt draft. */
    void cancelReceipt(Actor actor, long entityId, long receiptId, String reason);

    /**
     * Issues available stock from the selected bin immediately using FIFO.
     * Inventory strips and uppercases {@code reference}; that value together with {@code entityId} is this issue's
     * idempotency key. For a retry, quantities are converted by Catalog to each SKU's six-place base unit and
     * aggregated by SKU, lot/serial selection, and line memo. Input units, line order, and equivalent splits or
     * combinations do not affect equality; each memo's aggregate remains distinct for material attribution. The
     * bin, physical date, and normalized description must also match. An exact retry returns the original movement
     * without additional stock, FIFO-layer, movement, or audit effects. Reusing the reference with a changed
     * normalized payload is rejected before new physical effects.
     *
     * @param actor administrator with write access to the entity
     * @param entityId owning legal entity and scope of the issue reference
     * @param reference stable entity-scoped issue reference and retry key
     * @param binId active source bin
     * @param date physical movement date
     * @param description movement description, which must match on retry
     * @param lines requested SKU quantities and tracking selections; each memo preserves line-level attribution
     * @return the new movement, or the original movement for an exact retry
     * @throws IllegalArgumentException if a line is invalid, stock is insufficient, or the reference payload conflicts
     * @throws SecurityException if the actor cannot change inventory
     */
    InventoryMovement issue(Actor actor, long entityId, String reference, long binId, LocalDate date,
                            String description, List<StockItemRequest> lines);
    /** Reserves eligible stock by FEFO for dated lots and FIFO otherwise. */
    long reserve(Actor actor, long entityId, String reference, long skuId, BigDecimal quantity,
                 String unitCode, LocalDate date, String lotCode, String serialCode);
    /** Reads one reservation and its batch allocations. */
    InventoryReservation reservation(Actor actor, long entityId, long reservationId);
    /** Lists reservations by entity and status. */
    InventoryPage<InventoryReservation> searchReservations(Actor actor, long entityId, String text,
                                                              String status, int page, int size);
    /** Releases active stock; a RELEASED retry with the same normalized reason has no further effect.
     * A changed release reason or a FULFILLED reservation is rejected. */
    void releaseReservation(Actor actor, long entityId, long reservationId, String reason);
    /** Issues the exact reserved allocations using the reservation date as the movement date.
     * FULFILLED retries return the original movement ID. A RELEASED reservation cannot be fulfilled;
     * no accounting journal is written.
     * @param actor local administrator with access to the entity
     * @param entityId owning legal entity
     * @param reservationId immutable reservation identifier within that entity
     * @return stable Inventory movement identifier, including on retries
     * @throws IllegalArgumentException if the reservation is missing or not ACTIVE/FULFILLED
     * @throws SecurityException if the actor cannot change inventory
     */
    long fulfillReservation(Actor actor, long entityId, long reservationId);
    /** Issues the exact reserved allocations on the explicit physical movement date.
     * The date is persisted on the movement and any serialized item state. An exact same-date retry
     * of a FULFILLED reservation returns its original movement ID; a changed-date retry is rejected.
     * This operation joins the caller's REQUIRED transaction and writes no accounting journal.
     * @param actor local administrator with access to the entity
     * @param entityId owning legal entity
     * @param reservationId immutable reservation identifier within that entity
     * @param movementDate required physical Inventory movement date
     * @return stable Inventory movement identifier, including on exact same-date retries
     * @throws IllegalArgumentException if the reservation is missing, not ACTIVE/FULFILLED, the date is null,
     *         or a FULFILLED retry supplies a different movement date
     * @throws SecurityException if the actor cannot change inventory
     * @throws IllegalStateException if a fulfilled reservation has no issue movement
     */
    long fulfillReservation(Actor actor, long entityId, long reservationId, LocalDate movementDate);

    /** Creates a draft transfer between distinct active bins. */
    long createTransfer(Actor actor, long entityId, String reference, long sourceBinId,
                        long destinationBinId, LocalDate date, String description,
                        List<StockItemRequest> lines);
    /** Reads transfer lines and current lifecycle state. */
    InventoryTransfer transfer(Actor actor, long entityId, long transferId);
    /** Searches transfer documents by reference, description or SKU, with an optional lifecycle filter. */
    InventoryPage<InventoryTransfer> searchTransfers(Actor actor, long entityId, String text, String status,
                                                      int page, int size);
    /**
     * Dispatches every line using FIFO source allocations in one transaction. If any line fails, the
     * transfer remains DRAFT with no outward movement, allocations, balance/layer changes, transit,
     * history or audit effects. DISPATCHED/RECEIVED retries return the original outward movement ID;
     * CANCELLED transfers, including returned dispatches, cannot be dispatched again. Movement costs
     * preserve the consumed FIFO layer values and do not post accounting journals. New dispatch
     * rechecks active source and destination storage.
     *
     * @param actor administrator with write access to the entity
     * @param entityId owning legal entity
     * @param transferId immutable transfer identifier within that entity
     * @return stable outward movement identifier, including on retries
     * @throws IllegalArgumentException if the transfer is missing/foreign, not DRAFT, storage is inactive,
     *         or any line lacks available stock
     * @throws SecurityException if the actor cannot change inventory
     * @throws IllegalStateException if a dispatched/received transfer has no outward movement
     */
    long dispatchTransfer(Actor actor, long entityId, long transferId);
    /**
     * Receives all captured lines and creates destination FIFO layers in one transaction. If any line
     * fails, the transfer remains DISPATCHED with its in-transit quantities and no inward movement,
     * balance/layer changes, history or audit effects. The inward movement preserves the dispatched
     * quantities and exact cost values. RECEIVED retries return the original inward movement ID and
     * create no additional layers; DRAFT/CANCELLED transfers cannot be received. New receipt requires
     * active destination storage but may relocate dispatched goods after source storage or SKU
     * retirement. Historical retries do not recheck current eligibility.
     *
     * @param actor administrator with write access to the entity
     * @param entityId owning legal entity
     * @param transferId immutable transfer identifier within that entity
     * @return stable inward movement identifier, including on retries
     * @throws IllegalArgumentException if the transfer is missing/foreign, is not DISPATCHED, or
     *         destination storage is inactive
     * @throws SecurityException if the actor cannot change inventory
     * @throws IllegalStateException if a received transfer has no inward movement
     */
    long receiveTransfer(Actor actor, long entityId, long transferId);
    /**
     * Confirms all dispatched goods have physically returned to the original source bin.
     * Restores the exact captured quantities/costs and cancels the transfer atomically.
     * The original dispatch remains immutable; this operation creates a compensating event
     * and joins the caller transaction without writing accounting journals.
     *
     * @param actor administrator with access to the entity
     * @param entityId owning legal entity
     * @param transferId dispatched transfer identifier and implicit retry key
     * @param returnedOn physical return date, no earlier than dispatch
     * @param reason nonblank reason, at most 240 characters
     * @return stable reversal movement ID; exact date/reason retries return the original ID
     * @throws IllegalArgumentException for missing/foreign transfer, invalid state/date,
     *         inactive source storage or a changed retry payload
     * @throws SecurityException if the actor cannot change inventory
     * @throws IllegalStateException if a dispatched transfer has no captured allocations
     */
    long reverseDispatchedTransfer(Actor actor, long entityId, long transferId,
                                    LocalDate returnedOn, String reason);

    /** Cancels an undispatched transfer draft. */
    void cancelTransfer(Actor actor, long entityId, long transferId, String reason);

    /** Opens a bin count sheet with on-hand quantities snapshotted at creation. */
    long createCount(Actor actor, long entityId, String reference, long binId, LocalDate date);
    /** Reads count sheet lines and snapshot state. */
    InventoryCount count(Actor actor, long entityId, long countId);
    /**
     * Reads creation and lifecycle status events for an entity-owned receipt, transfer or count,
     * ordered by ascending revision. Reservation history is not included.
     *
     * @param actor persona with read access to the owning entity
     * @param entityId owning legal entity
     * @param documentType supported inventory document category
     * @param documentId document identifier within that entity
     * @return immutable history events in revision order
     * @throws IllegalArgumentException if the type or ID is invalid, or the document is missing/foreign
     * @throws SecurityException if the actor cannot read this entity
     */
    List<InventoryDocumentHistory> documentHistory(Actor actor, long entityId,
                                                    InventoryDocumentType documentType, long documentId);
    /** Searches count sheets by reference or bin, with an optional lifecycle filter. */
    InventoryPage<InventoryCount> searchCounts(Actor actor, long entityId, String text, String status,
                                                int page, int size);
    /** Records counted base quantity for a captured SKU/batch line. */
    void recordCount(Actor actor, long entityId, long countId, long skuId, String batchCode,
                     BigDecimal countedQuantity);
    /** Posts count variances only if opening on-hand snapshots still match current stock.
     * Posted retries return their original movement; stale drafts require cancellation/recount. */
    long postCount(Actor actor, long entityId, long countId);
    /** Cancels an unposted count sheet. */
    void cancelCount(Actor actor, long entityId, long countId, String reason);

    /** Applies a signed stock adjustment; positive additions require a cost, negative changes consume FIFO. */
    long adjust(Actor actor, long entityId, String reference, long binId, long skuId,
                BigDecimal signedQuantity, String unitCode, BigDecimal unitCost, LocalDate date,
                String lotCode, LocalDate expiresOn, List<String> serialNumbers, String reason);
    /** Receives a bounded return; exact entity/reference retries return the original movement ID.
     * Restock value is the difference between original issue-line extended-cost fractions before and after the
     * return, each rounded HALF_UP to cents; scrapped quantity advances the same cumulative returned quantity
     * but restores zero physical value. For an issue line of 3 EA / EUR 0.02, one-unit scrap/restock/restock
     * returns restore EUR 0.00 / EUR 0.00 / EUR 0.01. The rounded issue unit cost is not authoritative.
     * Changed source/quantity/bin/date/disposition/reason is rejected. New dates cannot precede issue; no journal
     * is written by this physical operation. */
    long receiveReturn(Actor actor, long entityId, String reference, long issueMovementId, int issueLineNumber,
                       long destinationBinId, BigDecimal quantity, LocalDate date, boolean restockable,
                       String reason);
    /** Issues supplier-return stock only from the verified FIFO layer(s) created by one posted receipt line.
     * Inventory owns the receipt-line/layer link and fails closed for missing or inconsistent lineage, unavailable
     * stock, and transferred quantities that no longer remain on their original layers; transfer descendants are
     * never inferred. A serialized line requires its exact serial selection.
     * The supplier-return ID is an entity-scoped idempotency key; exact retries return saved layer allocations,
     * while changed receipt, line, quantity, serials, date or reason are rejected. This physical operation
     * joins the caller's REQUIRED transaction and writes no accounting journal.
     *
     * @param actor administrator with write access to the entity
     * @param entityId owning legal entity
     * @param supplierReturnId stable source Procurement supplier-return ID
     * @param inventoryReceiptId posted source Inventory receipt
     * @param receiptLineNumber one-based source line within that receipt
     * @param baseQuantity positive quantity in the SKU's base unit
     * @param serialNumbers exact returned serials, or an empty list for bulk/lot stock
     * @param date physical supplier-return date, no earlier than the source receipt
     * @param reason required movement explanation
     * @return durable movement and exact original FIFO-layer allocations
     * @throws IllegalArgumentException for missing or invalid sources, insufficient original-layer stock,
     *         or a changed idempotency payload
     * @throws IllegalStateException if persisted source-layer lineage is incomplete or inconsistent
     * @throws SecurityException if the actor cannot change inventory
     */
    InventorySupplierReturnResult issueSupplierReturn(Actor actor, long entityId, long supplierReturnId,
                                                        long inventoryReceiptId, int receiptLineNumber,
                                                        BigDecimal baseQuantity, List<String> serialNumbers,
                                                        LocalDate date, String reason);
    /**
     * Establishes the trusted Workflow link for one posted issue line. Inventory verifies the link and
     * serializes it against ordinary returns; a source line with a committed return cannot be linked.
     *
     * @param actor administrator with write access to the entity
     * @param entityId owning legal entity
     * @param issueMovementId posted Inventory issue movement
     * @param issueLineNumber one-based source line within that movement
     * @throws IllegalArgumentException if the line is missing, invalid, already returned, or not verifiably linked
     * @throws IllegalStateException if the Workflow verifier is unavailable or fails
     * @throws SecurityException if the actor cannot change inventory
     */
    void establishWipSourceLink(Actor actor, long entityId, long issueMovementId, int issueLineNumber);

    /**
     * Records the Inventory source-cost allocation authorized by one persisted Workflow production event.
     * The quantity is in the source SKU's base unit. Production and WIP returns share one cumulative
     * quantity/cents stream; this operation creates no finished-goods movement or accounting journal.
     * An exact authorized event retry returns its saved evidence without advancing the stream.
     *
     * @param actor administrator with write access to the entity
     * @param entityId owning legal entity
     * @param workflowEventId stable Workflow event identifier
     * @param issueMovementId posted Inventory issue movement
     * @param issueLineNumber one-based source line within that movement
     * @param baseQuantity positive quantity consumed by this production event in Catalog base units
     * @param requestHash canonical hash of the complete Workflow event and operation payload
     * @return immutable persisted allocation evidence in the entity's functional currency
     * @throws IllegalArgumentException if the line is not linked, the event is not authorized, the
     *         quantity exceeds the remaining source quantity, or the event key has a changed payload
     * @throws IllegalStateException if the Workflow verifier is missing/fails or stored source evidence is inconsistent
     * @throws SecurityException if the actor cannot change inventory
     */
    InventoryWipDispositionEvent recordWipProductionDisposition(Actor actor, long entityId,
                                                                 long workflowEventId, long issueMovementId,
                                                                 int issueLineNumber, BigDecimal baseQuantity,
                                                                 String requestHash);

    /**
     * Returns unused WIP-linked material through the same shared source-line quantity/cents stream as
     * production. A restockable return creates a FIFO layer at the allocated source value; a non-restockable
     * return creates a zero-value physical movement while preserving its source-cost allocation as scrap evidence.
     * Exact authorized Workflow event retries return the saved result before checking current bin activity.
     *
     * @param actor administrator with write access to the entity
     * @param entityId owning legal entity
     * @param reference entity-unique physical return reference
     * @param workflowEventId stable Workflow event identifier
     * @param issueMovementId posted Inventory issue movement
     * @param issueLineNumber one-based source line within that movement
     * @param destinationBinId active Inventory destination bin for a new return
     * @param baseQuantity positive returned quantity in Catalog base units
     * @param date physical return date, no earlier than the source issue
     * @param restockable whether returned units re-enter available stock
     * @param reason required physical return explanation
     * @param requestHash canonical hash of the complete Workflow event and operation payload
     * @return immutable persisted disposition evidence, including the physical movement identifier
     * @throws IllegalArgumentException if the line/event is invalid, the quantity exceeds the remaining
     *         source quantity, the destination is inactive, or the event key has a changed payload
     * @throws IllegalStateException if the Workflow verifier is missing/fails or stored source evidence is inconsistent
     * @throws SecurityException if the actor cannot change inventory
     */
    InventoryWipDispositionEvent receiveWipLinkedReturn(Actor actor, long entityId, String reference,
                                                         long workflowEventId, long issueMovementId,
                                                         int issueLineNumber, long destinationBinId,
                                                         BigDecimal baseQuantity, LocalDate date,
                                                         boolean restockable, String reason, String requestHash);

    /**
     * Reads one persisted WIP disposition event by its exact Workflow event and source issue line.
     * The event ID is not a substitute for the entity, movement, and line identity.
     *
     * @param actor persona with read access to the owning entity
     * @param entityId owning legal entity
     * @param workflowEventId stable Workflow event identifier
     * @param issueMovementId posted Inventory issue movement
     * @param issueLineNumber one-based source line within that movement
     * @return the immutable persisted event evidence
     * @throws IllegalArgumentException if any identifier is invalid or no event matches the exact identity
     * @throws SecurityException if the actor cannot read this entity
     */
    InventoryWipDispositionEvent wipDispositionEvent(Actor actor, long entityId, long workflowEventId,
                                                      long issueMovementId, int issueLineNumber);

    /** Locks one linked WIP issue line after the entity lock and returns its immutable disposition stream.
     * The source-line lock is held through the caller's REQUIRED transaction so a Workflow terminal close can
     * reconcile every production and return event before taking the Manufacturing work-order lock.
     * @param actor persona with read access to the owning entity
     * @param entityId owning legal entity
     * @param issueMovementId posted Inventory issue movement
     * @param issueLineNumber one-based source line within that movement
     * @return all source-line disposition events in sequence order
     * @throws IllegalArgumentException if the line is missing or is not a linked WIP source
     * @throws SecurityException if the actor cannot read this entity
     */
    List<InventoryWipDispositionEvent> lockWipDispositionSourceLine(Actor actor, long entityId,
                                                                      long issueMovementId,
                                                                      int issueLineNumber);

    /**
     * Places a quality hold on unreserved, unheld stock of one bin/SKU/batch. {@code batchCode} is the
     * lot code (LOT), the serial (SERIAL, exactly one base unit) or {@code @BULK}. The hold lowers
     * availability only; on-hand and FIFO cost are unchanged. {@code holdReference} is the entity-scoped
     * idempotency key: an exact retry returns the original hold, a changed request is rejected. The
     * {@code sourceReference} is unique per entity and stock identity. Joins the caller's transaction.
     */
    InventoryQualityHold placeQualityHold(Actor actor, long entityId, String holdReference,
                                          long skuId, long binId, String batchCode,
                                          BigDecimal quantity, String unitCode,
                                          String sourceReference, String reason);
    /**
     * Releases part or all of the remaining held quantity back to availability. Each partial release uses
     * its own hold-scoped {@code releaseReference}; an exact retry returns the hold unchanged, a changed
     * payload is rejected, and cumulative releases cannot exceed the remaining held quantity.
     */
    InventoryQualityHold releaseQualityHold(Actor actor, long entityId, long holdId,
                                            String releaseReference, BigDecimal quantity,
                                            String unitCode, String sourceReference, String reason);
    /** Reads a hold with its append-only hold/release events. */
    InventoryQualityHold qualityHold(Actor actor, long entityId, long holdId);

    /** Sets or clears the bin/SKU low-stock threshold. */
    void setReorderPoint(Actor actor, long entityId, long binId, long skuId, BigDecimal threshold);
    /** Searches current stock with available, reserved, transit and reorder quantities. */
    InventoryPage<InventoryBalance> searchStock(Actor actor, long entityId, String text, Long warehouseId,
                                                 Long binId, int page, int size);
    /** Reads FIFO valuation as of current posted movements. */
    InventoryValuation valuation(Actor actor, long entityId, Long warehouseId);
    /**
     * Reads one entity-wide series of end-of-day on-hand FIFO values for an inclusive interval of at most
     * 366 calendar days. Values use immutable posted movement costs and the entity's functional currency;
     * reserved and quality-held stock remain included once, while transfer-in-transit value is excluded.
     * A COMPLETE result contains one value for every date, including days without movement. INCOMPLETE
     * means movement evidence cannot be reconciled to current on-hand balances and FIFO layers, or implies
     * a negative historical position; it contains no daily values rather than a substituted current value.
     *
     * @param actor persona with read access to the owning entity
     * @param entityId owning legal entity
     * @param startsOn inclusive first physical movement date to report
     * @param endsOn inclusive final physical movement date to report
     * @return daily FIFO values and whether immutable movement evidence proves them
     * @throws IllegalArgumentException if either date is missing, the interval is reversed, or it exceeds 366 days
     * @throws SecurityException if the actor cannot read this entity
     */
    InventoryValuationSeries valuationByDay(Actor actor, long entityId, LocalDate startsOn, LocalDate endsOn);
    /**
     * Reads FIFO carrying value grouped by the current Catalog category assignment, optionally for one
     * warehouse. Category values reconcile exactly to {@link InventoryValuation#totalValue()}; an SKU
     * without a category is grouped under {@code UNCATEGORIZED}. Shares are value ratios rounded to four
     * decimal places HALF_UP, not percentages or quantity shares. A zero total returns an empty list.
     *
     * @param actor persona with read access to the owning entity
     * @param entityId owning legal entity
     * @param warehouseId optional warehouse filter
     * @return immutable category values in category-code order
     * @throws IllegalArgumentException if the entity or warehouse is not available
     * @throws IllegalStateException if Catalog category evidence cannot reconcile to the Inventory valuation
     * @throws SecurityException if the actor cannot read this entity
     */
    List<InventoryCategoryValue> valuationByCategory(Actor actor, long entityId, Long warehouseId);
    /**
     * Reads one immutable physical-stock event by its stable identifier.
     * Costs are in the owning entity's functional currency; no journal is implied.
     *
     * @param actor persona with read access to the owning entity
     * @param entityId owning legal entity; an identifier never bypasses entity scope
     * @param movementId identifier returned by a successful physical command
     * @return the movement and its immutable quantity/cost line snapshots
     * @throws IllegalArgumentException if the movement does not exist in this entity
     * @throws SecurityException if the actor cannot read this entity
     */
    InventoryMovement movement(Actor actor, long entityId, long movementId);
    /** Searches immutable movement history by literal reference, SKU or description. */
    InventoryPage<InventoryMovement> searchMovements(Actor actor, long entityId, String text,
                                                       int page, int size);
    /**
     * Reads physical movement lines for an exact SKU/batch identity, including depleted stock.
     * Serial batch codes preserve case; use canonical codes from the existing public snapshots.
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param skuId Inventory SKU identity, scoped to this entity
     * @param batchCode canonical batch/serial code, 1–60 characters; bulk uses @BULK
     * @param page zero-based page, at most 1000
     * @param size page size from 1 through 100
     * @return matching immutable lines in descending date/event and ascending line order
     * @throws IllegalArgumentException for missing identity or invalid code/paging
     * @throws SecurityException for denied entity access
     * @throws IllegalStateException for a return missing its recorded disposition
     */
    InventoryPage<InventoryTraceEntry> traceBatch(Actor actor, long entityId, long skuId,
                                                  String batchCode, int page, int size);
    /**
     * Opens a bounded evidence snapshot for subsequent exact-identity trace pages. The token binds
     * this entity, the inclusive movement-recorded-time cutoff and the highest movement ID visible
     * while holding the Inventory entity lock. Later movement inserts cannot shift its pages.
     *
     * @param actor persona with read access to the entity
     * @param entityId owning legal entity
     * @param asOf inclusive recorded-time cutoff; movement business dates are not used as evidence time
     * @return immutable snapshot metadata and its opaque paging token
     * @throws IllegalArgumentException if the entity or cutoff is invalid
     * @throws SecurityException if the actor cannot read this entity
     */
    InventoryTraceSnapshot openTraceSnapshot(Actor actor, long entityId, Instant asOf);
    /**
     * Reads one page of exact-identity movement evidence using an opened snapshot. The canonical batch
     * code is case-sensitive, and the SKU is part of the identity. Every page rechecks entity access.
     * `COMPLETE` means all matching rows fit within the allowed pages; follow `hasNext` to exhaust them.
     * `INCOMPLETE` means the exact total exceeds that bound. `UNAVAILABLE` means the batch exists but
     * has no movement evidence at the snapshot cutoff. A return without its persisted disposition fails.
     *
     * @param actor persona with read access to the entity
     * @param entityId owning legal entity; it must match the token
     * @param skuId Inventory SKU identity scoped to this entity
     * @param batchCode canonical batch/serial code; bulk uses `@BULK`
     * @param snapshotToken token returned by {@link #openTraceSnapshot(Actor, long, Instant)}
     * @param page zero-based page from 0 through 1000
     * @param size page size from 1 through 100
     * @return immutable movement-line page with exact total and completeness
     * @throws IllegalArgumentException for a malformed/foreign token, missing identity or invalid bounds
     * @throws SecurityException if the actor cannot read this entity
     * @throws IllegalStateException if a matching return movement lacks its recorded disposition
     */
    InventoryTracePage traceBatch(Actor actor, long entityId, long skuId, String batchCode,
                                  String snapshotToken, int page, int size);
    /** Searches current lot balances, excluding expired lots from the available quantity. */
    InventoryPage<InventoryLot> searchLots(Actor actor, long entityId, String text, int page, int size);
    /** Searches serial history including issued, scrapped and in-transit identities. */
    InventoryPage<InventorySerial> searchSerials(Actor actor, long entityId, String text, int page, int size);
}
