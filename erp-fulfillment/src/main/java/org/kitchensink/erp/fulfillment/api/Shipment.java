// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.api;

import java.time.Instant;
import java.util.List;

/** Shipment, address, carrier, parcel and event snapshots owned by Fulfillment. */
public record Shipment(long id, long entityId, String reference, long waveId, String waveReference,
                       long salesOrderId, String salesOrderReference, String status, String recipient,
                       String address, String city, String postalCode, String countryCode,
                       String carrier, String service, String currency, Long selectedRateId,
                       String trackingNumber, Instant createdAt, List<Parcel> parcels,
                       List<ShippingRate> rates, List<TrackingEvent> events,
                       List<ShipmentException> exceptions, List<FulfillmentHistory> history) {
    /** Defensively copies shipment collections.
     * @param id shipment identifier
     * @param entityId owning legal entity
     * @param reference entity-unique shipment reference
     * @param waveId source pick wave
     * @param waveReference source wave snapshot
     * @param salesOrderId linked order
     * @param salesOrderReference linked order snapshot
     * @param status current shipment lifecycle state
     * @param recipient delivery recipient snapshot
     * @param address street address snapshot
     * @param city destination city snapshot
     * @param postalCode destination postal code snapshot
     * @param countryCode ISO country code snapshot
     * @param carrier selected carrier
     * @param service selected carrier service
     * @param currency quoted entity currency
     * @param selectedRateId chosen local rate quote
     * @param trackingNumber local simulated tracking reference
     * @param createdAt creation instant
     * @param parcels package contents and dimensions
     * @param rates local carrier-rate history
     * @param events carrier tracking history
     * @param exceptions shipment exception history
     * @param history append-only status events
     */
    public Shipment {
        parcels = List.copyOf(parcels);
        rates = List.copyOf(rates);
        events = List.copyOf(events);
        exceptions = List.copyOf(exceptions);
        history = List.copyOf(history);
    }
}
