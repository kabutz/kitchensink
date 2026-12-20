// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

/** Lifecycle of a Workflow-owned Service ticket to Workforce appointment relationship. */
public enum ServiceAppointmentState {
    /** The Workforce appointment is booked and blocks ticket transitions that leave OPEN or IN_PROGRESS. */
    ACTIVE,
    /** The appointment was explicitly cancelled; the record and its history are retained. */
    CANCELLED
}
