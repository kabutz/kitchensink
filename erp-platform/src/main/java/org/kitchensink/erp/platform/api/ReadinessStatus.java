// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

/** Filter for recorded configuration readiness outcomes. */
public enum ReadinessStatus {
    /** Include both outcomes. */
    ALL,
    /** Include passed checks. */
    PASSED,
    /** Include failed checks. */
    FAILED
}
