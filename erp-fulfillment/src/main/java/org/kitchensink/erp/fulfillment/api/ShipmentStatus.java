// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.api;

/** Shipment lifecycle from packing through local carrier simulation. */
public enum ShipmentStatus {
    /** Parcels are being built and rated. */
    PACKING,
    /** Parcel contents and a carrier rate have been frozen. */
    PACKED,
    /** Stock was issued and Sales was updated atomically. */
    CONFIRMED,
    /** Shipment has been handed to the simulated carrier. */
    IN_TRANSIT,
    /** An open carrier or operator exception needs handling. */
    EXCEPTION,
    /** Delivery was recorded with proof. */
    DELIVERED
}
