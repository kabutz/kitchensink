// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

/** Planning classification for a material requirement; it does not create an order. */
public enum MrpSourcingMethod {
    /** A draft planned-work-order suggestion. */
    MAKE,
    /** A draft planned-purchase suggestion. */
    BUY
}