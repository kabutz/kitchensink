// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.api;

/** Locally simulated carrier milestones. */
public enum TrackingEventType {
    /** Parcel accepted by its carrier. */
    PICKED_UP,
    /** Parcel is moving through the carrier network. */
    IN_TRANSIT,
    /** Parcel is on the final delivery route. */
    OUT_FOR_DELIVERY,
    /** Delivery completed with recipient proof. */
    DELIVERED,
    /** A delivery attempt failed and requires exception handling. */
    FAILED,
    /** A carrier reports a non-delivery exception. */
    EXCEPTION
}
