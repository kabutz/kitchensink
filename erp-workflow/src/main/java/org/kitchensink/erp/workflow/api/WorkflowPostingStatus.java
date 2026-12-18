// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

/** Durable state of a Workflow-posted Workforce source. */
public enum WorkflowPostingStatus {
    /** Source has one validated posted Accounting journal. */
    POSTED,
    /** The posted source retains its linked Accounting reversal. */
    REVERSED
}