// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

/** Append-only maintenance-plan history event. */
public enum MaintenancePlanEventType {
    /** The plan and its initial next-due date were recorded. */
    CREATED,
    /** An operator recorded completed maintenance and advanced the next-due date. */
    COMPLETED,
    /** The plan was cancelled and stopped contributing schedule occurrences. */
    CANCELLED
}