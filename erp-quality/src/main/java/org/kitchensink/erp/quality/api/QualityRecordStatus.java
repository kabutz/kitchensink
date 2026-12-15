// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

/** Lifecycle states used by persisted quality records. */
public enum QualityRecordStatus {
    /** Newly recorded quality item. */
    OPEN,
    /** Nonconformance investigation is underway. */
    UNDER_REVIEW,
    /** A nonconformance requires corrective or preventive action. */
    ACTION_REQUIRED,
    /** Supplier response has been requested. */
    AWAITING_SUPPLIER,
    /** A supplier response has been recorded. */
    SUPPLIER_RESPONDED,
    /** A corrective or preventive action is underway. */
    IN_PROGRESS,
    /** A corrective or preventive action is ready for verification. */
    COMPLETED,
    /** A corrective or preventive action has been verified. */
    VERIFIED,
    /** A quality record is resolved but retained in history. */
    RESOLVED,
    /** A completed quality record is closed and retained in history. */
    CLOSED
}