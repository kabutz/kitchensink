// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

/** Outcome of a non-persisting technician dispatch eligibility preview. */
public enum ServiceDispatchStatus {
    /** A skilled technician has no overlapping booking in the supplied snapshot. */
    ASSIGNABLE,
    /** No supplied technician has every required skill. */
    NO_SKILLED_TECHNICIAN,
    /** Skilled technicians exist, but each has an overlapping booking. */
    NO_AVAILABLE_TECHNICIAN
}