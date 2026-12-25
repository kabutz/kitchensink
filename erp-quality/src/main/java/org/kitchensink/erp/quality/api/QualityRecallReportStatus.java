// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

/** Overall status of the separately captured evidence composition. */
public enum QualityRecallReportStatus {
    /** Every required source reported complete evidence. */
    COMPLETE,
    /** One or more required sources did not report complete evidence. */
    INCOMPLETE
}