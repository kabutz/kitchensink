// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.projects.api;

/**
 * Stable kind of the Workforce-owned source behind a cost snapshot. Together with the entity, source module and the
 * source document and line IDs it identifies one source; equal numeric IDs of different kinds are distinct sources.
 */
public enum ProjectCostSourceKind {
    /** An approved Workforce time entry. */
    TIME_ENTRY,
    /** An approved Workforce expense claim. */
    EXPENSE_CLAIM,
    /** An approved signed correction, which has its own source document and line IDs. */
    CORRECTION
}
