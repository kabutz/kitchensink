// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.projects.api;

/** Category of immutable Workforce-approved cost information held by Projects. */
public enum ProjectCostSnapshotType {
    /** Approved Workforce timesheet cost. */
    TIME,
    /** Approved Workforce expense cost. */
    EXPENSE,
    /** Approved signed correction to an existing snapshot. */
    CORRECTION
}