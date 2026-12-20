// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

/** Origin of an invoice document. */
public enum ReceivableInvoiceSourceType {
    /** Billed from a Sales order billable quantity. */
    SALES,
    /** Manual / milestone / pro forma style invoice. */
    MANUAL,
    /** Draft invoice sourced from subscription billing. */
    SUBSCRIPTION,
    /** Posted from an immutable, verified Service billable-work source by Workflow. */
    SERVICE,
    /** Buyer obligation for a confirmed fixed-asset disposal; posts to disposal clearing, not revenue. */
    ASSET_DISPOSAL
}
