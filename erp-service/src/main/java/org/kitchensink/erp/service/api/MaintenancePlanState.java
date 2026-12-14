// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

/** Lifecycle state for an entity-owned preventive-maintenance plan. */
public enum MaintenancePlanState {
    /** The plan contributes due dates to schedule previews and can record completion. */
    ACTIVE,
    /** The plan is retained in history but no longer contributes due dates. */
    CANCELLED
}