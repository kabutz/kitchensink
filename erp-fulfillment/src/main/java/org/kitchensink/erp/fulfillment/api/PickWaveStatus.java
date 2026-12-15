// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.api;

/** Pick-wave lifecycle; only OPEN waves accept picks. */
public enum PickWaveStatus {
    /** Awaiting warehouse release. */
    DRAFT,
    /** Released and available for picking. */
    OPEN,
    /** Every reserved line has been picked. */
    PICKED,
    /** Cancelled before picking; Sales reservations are released. */
    CANCELLED
}
