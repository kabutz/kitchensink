// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.kitchensink.erp.foundation.api.Actor;

/** Public Fulfillment commands and queries; Inventory owns every physical stock effect. */
public interface FulfillmentService {
    /** Creates a draft wave from active reservations on one submitted Sales order.
     * @param actor current local persona
     * @param entityId owning legal entity
     * @param reference entity-unique wave reference
     * @param salesOrderId submitted Sales order
     * @param salesReservationIds active Sales reservation identifiers
     * @return existing or newly created wave identifier
     */
    long createPickWave(Actor actor, long entityId, String reference, long salesOrderId,
                        List<Long> salesReservationIds);

    /** Reads one entity-owned wave with its reservation and item snapshots.
     * @param actor current persona
     * @param entityId owning legal entity
     * @param waveId wave identifier
     * @return wave and lines
     */
    PickWave pickWave(Actor actor, long entityId, long waveId);

    /** Searches waves by literal reference, order reference or SKU.
     * @param actor current persona
     * @param entityId owning legal entity
     * @param text literal search text
     * @param status optional lifecycle filter
     * @param page nonnegative zero-based page whose offset (page × size) fits a signed int
     * @param size bounded page size
     * @return matching wave page
     */
    FulfillmentPage<PickWave> searchPickWaves(Actor actor, long entityId, String text,
                                               PickWaveStatus status, int page, int size);

    /** Releases a draft wave to the warehouse floor.
     * @param actor current persona
     * @param entityId owning legal entity
     * @param waveId wave identifier
     */
    void releasePickWave(Actor actor, long entityId, long waveId);

    /** Records the exact reserved quantity picked; over-picking and short confirmation are rejected.
     * @param actor current persona
     * @param entityId owning legal entity
     * @param waveId wave identifier
     * @param lineNumber wave line number
     * @param quantity physically picked quantity in the SKU's base unit
     */
    void recordPick(Actor actor, long entityId, long waveId, int lineNumber, BigDecimal quantity);

    /** Cancels an unpicked wave and releases its Sales reservations.
     * @param actor current persona
     * @param entityId owning legal entity
     * @param waveId wave identifier
     * @param reason cancellation reason
     */
    void cancelPickWave(Actor actor, long entityId, long waveId, String reason);

    /** Opens a shipment draft and snapshots the destination supplied by the operator.
     * Exact normalized retries return the original identifier. Destination fields are
     * compared independently; changing field boundaries rejects the reused reference.
     * @param actor current persona
     * @param entityId owning legal entity
     * @param reference entity-unique shipment reference
     * @param waveId fully picked wave
     * @param recipient delivery recipient
     * @param address street address
     * @param city destination city
     * @param postalCode destination postal code
     * @param countryCode two-letter destination country
     * @return shipment identifier
     */
    long createShipment(Actor actor, long entityId, String reference, long waveId, String recipient,
                        String address, String city, String postalCode, String countryCode);

    /** Reads one shipment, parcels, selected rate and rate history, tracking events and exceptions.
     * @param actor current persona
     * @param entityId owning legal entity
     * @param shipmentId shipment identifier
     * @return immutable shipment snapshot
     */
    Shipment shipment(Actor actor, long entityId, long shipmentId);

    /** Searches shipments by reference, order, recipient or tracking number.
     * @param actor current persona
     * @param entityId owning legal entity
     * @param text literal search text
     * @param status optional shipment state
     * @param page nonnegative zero-based page whose offset (page × size) fits a signed int
     * @param size bounded page size
     * @return matching shipments
     */
    FulfillmentPage<Shipment> searchShipments(Actor actor, long entityId, String text,
                                               ShipmentStatus status, int page, int size);

    /**
     * Opens an entity-scoped snapshot of committed tracking events at or below the inclusive cutoff.
     * The token binds the highest visible tracking-event ID so later delivery proofs cannot shift pages.
     *
     * @param actor persona with read access to the entity
     * @param entityId owning legal entity
     * @param asOf inclusive cutoff for persisted and carrier-reported delivery times
     * @return immutable snapshot metadata and opaque paging token
     * @throws IllegalArgumentException if the entity or cutoff is invalid
     * @throws SecurityException if the actor cannot read this entity
     */
    FulfillmentDeliveryEvidenceSnapshot openDeliveredEvidenceSnapshot(Actor actor, long entityId, Instant asOf);

    /**
     * Reads exact SKU/batch/serial shipment lines only when an immutable Inventory issue link and matching
     * persisted DELIVERED event/proof exist. Account identity/name come from the Sales order snapshot; the
     * recipient is delivery proof only. No delivered matches is a complete empty page. BULK is UNTRACEABLE;
     * an identity with no committed Inventory movement evidence is UNAVAILABLE.
     *
     * @param actor persona with read access to the entity
     * @param entityId owning legal entity, equal to the snapshot token's entity
     * @param skuId exact Catalog SKU identity
     * @param batchCode canonical Inventory batch/lot code; serial batches use the stored serial as this value
     * @param serialCode canonical serial, or null for lot-tracked stock
     * @param snapshotToken token returned by {@link #openDeliveredEvidenceSnapshot(Actor, long, Instant)}
     * @param page zero-based page from 0 through 1000
     * @param size page size from 1 through 100
     * @return immutable page with exact total and explicit completeness
     * @throws IllegalArgumentException for invalid identity, page bounds or malformed/foreign token
     * @throws SecurityException if the actor cannot read this entity
     * @throws IllegalStateException if Sales or Inventory links conflict with persisted Fulfillment evidence
     */
    DeliveredShipmentEvidencePage searchDeliveredEvidence(Actor actor, long entityId, long skuId,
                                                           String batchCode, String serialCode,
                                                           String snapshotToken, int page, int size);

    /** Adds a package to an editable shipment.
     * @param actor current persona
     * @param entityId owning legal entity
     * @param shipmentId shipment identifier
     * @param reference parcel reference, unique in the entity
     * @param packaging packaging type
     * @param weightKg positive gross weight, up to 999999999.999 kg with exact three-place precision
     * @param lengthCm positive outside length, up to 9999999999.99 cm with exact two-place precision
     * @param widthCm positive outside width, up to 9999999999.99 cm with exact two-place precision
     * @param heightCm positive outside height, up to 9999999999.99 cm with exact two-place precision
     * @return parcel identifier
     */
    long createParcel(Actor actor, long entityId, long shipmentId, String reference, String packaging,
                      BigDecimal weightKg, BigDecimal lengthCm, BigDecimal widthCm, BigDecimal heightCm);

    /** Assigns picked quantity to a parcel without exceeding the wave-line quantity.
     * @param actor current persona
     * @param entityId owning legal entity
     * @param shipmentId shipment identifier
     * @param parcelId parcel identifier
     * @param waveLineNumber picked wave line
     * @param quantity quantity to pack
     */
    void addParcelLine(Actor actor, long entityId, long shipmentId, long parcelId,
                       int waveLineNumber, BigDecimal quantity);

    /** Removes a line allocation before the packing slip is frozen.
     * @param actor current persona
     * @param entityId owning legal entity
     * @param shipmentId shipment identifier
     * @param parcelId parcel identifier
     * @param waveLineNumber picked wave line
     */
    void removeParcelLine(Actor actor, long entityId, long shipmentId, long parcelId, int waveLineNumber);

    /**
     * Creates deterministic local carrier-rate snapshots for the shipment's current package weights.
     * Each quote is service base plus total package weight times the per-kilogram rate, rounded HALF_UP
     * to the entity currency's minor unit. Quotes are indicative only and never post a freight charge.
     * An exact request-key retry returns the original quote set; reusing the key for changed package
     * weights is rejected.
     * @param actor current persona
     * @param entityId owning legal entity
     * @param shipmentId shipment identifier
     * @param requestKey idempotency key for this simulation request
     * @return available local carrier rates
     * @throws IllegalArgumentException if the shipment is not editable, has no valid parcels, or the key
     *         conflicts with an earlier request
     * @throws SecurityException if the actor cannot change Fulfillment
     */
    List<ShippingRate> simulateRates(Actor actor, long entityId, long shipmentId, String requestKey);

    /** Selects a quote belonging to this shipment.
     * @param actor current persona
     * @param entityId owning legal entity
     * @param shipmentId shipment identifier
     * @param rateId rate identifier
     */
    void selectRate(Actor actor, long entityId, long shipmentId, long rateId);

    /** Freezes fully allocated parcels and the selected rate as a packing slip.
     * @param actor current persona
     * @param entityId owning legal entity
     * @param shipmentId shipment identifier
     */
    void markPacked(Actor actor, long entityId, long shipmentId);

    /** Reads the immutable packing-slip snapshot for a packed or confirmed shipment.
     * @param actor current persona
     * @param entityId owning legal entity
     * @param shipmentId shipment identifier
     * @return shipment contents and destination snapshot
     */
    Shipment packingSlip(Actor actor, long entityId, long shipmentId);

    /** Issues each active reservation and updates Sales atomically, once per shipment.
     * @param actor current persona
     * @param entityId owning legal entity
     * @param shipmentId packed shipment identifier
     */
    void confirmShipment(Actor actor, long entityId, long shipmentId);

    /**
     * Confirms a packed shipment using its explicit physical shipment date. A first transition from PACKED
     * reports {@link ShipmentConfirmation#newlyConfirmed()} as true; exact retries and already-confirmed
     * shipments report false and return the original Inventory movement identifiers. Date-aware retries must
     * match the persisted movement date. This operation and its Sales/Inventory effects join the caller's
     * REQUIRED transaction; a false result must not be treated as a new confirmation for atomic orchestration.
     * The legacy overload remains available with its existing reservation-date behavior.
     *
     * @param actor current local persona
     * @param entityId owning legal entity
     * @param shipmentId shipment identifier
     * @param shippedOn explicit physical shipment business date
     * @return whether this call performed the PACKED-to-CONFIRMED transition and its Inventory movement IDs
     * @throws IllegalArgumentException if the shipment is not PACKED or already confirmed with a different date
     * @throws IllegalStateException if persisted Sales, Fulfillment and Inventory evidence is inconsistent
     * @throws SecurityException if the actor cannot change Fulfillment, Sales and Inventory in this entity
     */
    ShipmentConfirmation confirmShipment(Actor actor, long entityId, long shipmentId, LocalDate shippedOn);

    /** Hands a confirmed shipment to its locally simulated carrier.
     * @param actor current persona
     * @param entityId owning legal entity
     * @param shipmentId shipment identifier
     */
    void dispatchShipment(Actor actor, long entityId, long shipmentId);

    /** Records an idempotent simulated tracking milestone.
     * Exact retries return the original event, including after a shipment state change.
     * Each text field must match independently; changed payloads reject without effect.
     * @param actor current persona
     * @param entityId owning legal entity
     * @param shipmentId shipment identifier
     * @param carrierEventId carrier event idempotency key
     * @param type simulated carrier milestone
     * @param occurredAt carrier event time
     * @param detail event detail
     * @param recipientName required delivered-to recipient for DELIVERED
     * @param proofReference required local proof reference for DELIVERED
     * @return tracking event identifier
     */
    long recordTrackingEvent(Actor actor, long entityId, long shipmentId, String carrierEventId,
                             TrackingEventType type, Instant occurredAt, String detail,
                             String recipientName, String proofReference);

    /** Opens a manually reported shipment exception.
     * @param actor current persona
     * @param entityId owning legal entity
     * @param shipmentId shipment identifier
     * @param type exception category
     * @param detail observed facts
     * @return exception identifier
     */
    long openException(Actor actor, long entityId, long shipmentId, String type, String detail);

    /** Resolves an open exception by redelivery or operator closure.
     * @param actor current persona
     * @param entityId owning legal entity
     * @param exceptionId exception identifier
     * @param resolution resolution action
     * @param notes resolution notes, up to 240 characters, retained verbatim in history
     */
    void resolveException(Actor actor, long entityId, long exceptionId,
                         ExceptionResolution resolution, String notes);

    /** Searches shipment exceptions in stable newest-first order.
     * @param actor current persona
     * @param entityId owning legal entity
     * @param openOnly whether to include only open exceptions
     * @param page nonnegative zero-based page whose offset (page × size) fits a signed int
     * @param size bounded page size
     * @return exception page
     */
    FulfillmentPage<ShipmentException> searchExceptions(Actor actor, long entityId,
                                                          boolean openOnly, int page, int size);

    /**
     * Reads immutable physical issue sources for a shipment, without writing journals.
     * Unconfirmed shipments return no effects; quantities/costs are signed outward.
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param shipmentId shipment whose exact Inventory events should be read
     * @return stable, ordered stock effects with base units and functional currency
     * @throws IllegalArgumentException if the shipment is missing or belongs to other books
     * @throws SecurityException if entity access is denied
     * @throws IllegalStateException if persisted physical evidence is inconsistent
     */
    List<FulfillmentStockEffect> shipmentStockEffects(Actor actor, long entityId, long shipmentId);

    /**
     * Reads disposition events with their original issue lineage and signed stock value.
     * Quarantined/inspected receipts without disposition return no effects. Scrap reports
     * physical returned quantity but zero on-hand/value change. Restock value is the difference between
     * original issue-line extended-cost fractions before and after cumulative returns, each rounded HALF_UP
     * to cents; scrap advances that same source-line quantity but remains zero physical value. For 3 EA / EUR
     * 0.02, one-unit scrap/restock/restock effects carry EUR 0.00 / EUR 0.00 / EUR 0.01. No journal is implied.
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param returnId Fulfillment return receipt identifier
     * @return stable, ordered return effects sourced through Inventory's public reads
     * @throws IllegalArgumentException if the return is missing or belongs to other books
     * @throws SecurityException if entity access is denied
     * @throws IllegalStateException if persisted physical evidence is inconsistent
     */
    List<FulfillmentStockEffect> returnStockEffects(Actor actor, long entityId, long returnId);

    /** Receives an approved Sales return into Fulfillment quarantine, allowing partial quantities.
     * @param actor current persona
     * @param entityId owning legal entity
     * @param reference unique receipt reference
     * @param salesReturnId approved Sales return authorization
     * @param lines quantities received against its authorized Sales lines
     * @throws IllegalArgumentException if the line list or any line is null, or its payload is invalid
     * @return return receipt identifier
     */
    long receiveReturn(Actor actor, long entityId, String reference, long salesReturnId,
                       List<ReturnLineRequest> lines);

    /** Reads one quarantine receipt and its inspection history.
     * @param actor current persona
     * @param entityId owning legal entity
     * @param returnId fulfillment return receipt identifier
     * @return return receipt snapshot
     */
    FulfillmentReturn returnDocument(Actor actor, long entityId, long returnId);

    /** Searches quarantine and inspected return receipts.
     * @param actor current persona
     * @param entityId owning legal entity
     * @param text literal reference or Sales authorization search
     * @param status optional return lifecycle filter
     * @param page nonnegative zero-based page whose offset (page × size) fits a signed int
     * @param size bounded page size
     * @return matching receipt page
     */
    FulfillmentPage<FulfillmentReturn> searchReturns(Actor actor, long entityId, String text,
                                                     String status, int page, int size);

    /** Opens an entity-scoped snapshot of physical return receipts in a received-time interval.
     * The opaque token binds the interval, cutoff and receipt/history high-water marks so later receipts
     * and lifecycle changes cannot shift or rewrite its pages.
     * @param actor persona with read access to the entity
     * @param entityId owning legal entity
     * @param startsAtInclusive inclusive lower bound for physical receipt time
     * @param endsAtExclusive exclusive upper bound for physical receipt time
     * @param asOf inclusive cutoff for receipt and lifecycle evidence visible in the snapshot
     * @return immutable snapshot metadata and opaque paging token
     * @throws IllegalArgumentException if the bounds are invalid
     * @throws SecurityException if the actor cannot read this entity
     */
    FulfillmentReceivedReturnSnapshot openReceivedReturnCohortSnapshot(Actor actor, long entityId,
                                                                        Instant startsAtInclusive,
                                                                        Instant endsAtExclusive,
                                                                        Instant asOf);

    /** Reads one deterministic page of physically received returns from an opened cohort snapshot.
     * Lines carry only physical quantities and their exact Sales order, authorization and Sales-line
     * identities; this read does not imply a financial credit or revenue reversal.
     * @param actor persona with read access to the entity
     * @param entityId owning legal entity, equal to the snapshot token's entity
     * @param snapshotToken token returned by {@link #openReceivedReturnCohortSnapshot(Actor, long, Instant,
     *        Instant, Instant)}
     * @param page zero-based page from 0 through 1000
     * @param size page size from 1 through 100
     * @return immutable page with receipt count, snapshot metadata and completeness
     * @throws IllegalArgumentException for invalid page bounds or malformed/foreign token
     * @throws SecurityException if the actor cannot read this entity
     * @throws IllegalStateException if a receipt has inconsistent persisted history or lines
     */
    FulfillmentReceivedReturnCohortPage searchReceivedReturnCohort(Actor actor, long entityId,
                                                                    String snapshotToken,
                                                                    int page, int size);

    /** Records a one-time inspection; DAMAGED goods remain unavailable in quarantine.
     * @param actor current persona
     * @param entityId owning legal entity
     * @param returnId return receipt identifier
     * @param lineNumber receipt line
     * @param condition inspection outcome, excluding PENDING
     * @param notes inspection observations, up to 240 characters, retained verbatim on the line and in history
     */
    void inspectReturnLine(Actor actor, long entityId, long returnId, int lineNumber,
                           ReturnCondition condition, String notes);

    /** Posts inspected quantities to Inventory restock or scrap and closes quarantine custody.
     * @param actor current persona
     * @param entityId owning legal entity
     * @param returnId inspected return receipt
     * @param destinationBinId active Inventory bin for restockable lines
     * @param date stock movement date; exact posted retries must keep original date/bin
     * @throws IllegalArgumentException if date is missing or a retry changes date/bin
     */
    void postReturnDisposition(Actor actor, long entityId, long returnId,
                               long destinationBinId, LocalDate date);
}
