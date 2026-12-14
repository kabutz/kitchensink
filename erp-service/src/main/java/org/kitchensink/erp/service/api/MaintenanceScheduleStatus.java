// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

/** Date classification for one calculated preventive-maintenance occurrence. */
public enum MaintenanceScheduleStatus {
    /** The due date is before the preview's inclusive planning date. */
    OVERDUE,
    /** The due date is the preview's planning date. */
    DUE,
    /** The due date follows the preview's planning date. */
    UPCOMING
}
