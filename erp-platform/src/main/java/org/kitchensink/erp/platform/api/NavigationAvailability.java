// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

/** Whether a navigation entry currently has an implemented destination. */
public enum NavigationAvailability {
    /** The entry links to an implemented page. */
    AVAILABLE,
    /** The entry is displayed without a link or page routes. */
    UNAVAILABLE
}