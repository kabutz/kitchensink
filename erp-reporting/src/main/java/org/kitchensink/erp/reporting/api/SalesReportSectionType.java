// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

/** Distinguishes independently paged measure bases in the sales report. */
public enum SalesReportSectionType {
    /** Immutable net amount captured when an order was first submitted, with later changes shown separately. */
    ORDER_INTAKE,
    /** Posted Sales invoices and linked posted adjustments, including separately dated reversals. */
    POSTED_INVOICE,
    /** Physical return receipts and received quantities, separate from invoice credits. */
    RECEIVED_RETURN
}