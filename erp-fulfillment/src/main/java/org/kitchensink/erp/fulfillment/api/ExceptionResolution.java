// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.api;

/** Safe operator decisions for a shipment exception. */
public enum ExceptionResolution {
    /** Schedule a local redelivery attempt without another stock issue. */
    REDELIVER,
    /** Close the operational case after contact or investigation. */
    CLOSE
}
