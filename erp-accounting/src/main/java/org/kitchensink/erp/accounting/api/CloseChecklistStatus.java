// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

/** Accounting-only status for a read-only fiscal-period checklist. */
public enum CloseChecklistStatus {
    /** The Platform-owned fiscal period is closed. */
    PLATFORM_PERIOD_CLOSED,
    /** The Accounting close overlay is already closed. */
    ACCOUNTING_OVERLAY_CLOSED,
    /** Draft journals remain in the inclusive fiscal-period range. */
    DRAFT_JOURNALS_REMAIN,
    /** Accounting has no draft-journal blocker; this is not cross-module close evidence. */
    ACCOUNTING_CHECKS_CLEAR
}