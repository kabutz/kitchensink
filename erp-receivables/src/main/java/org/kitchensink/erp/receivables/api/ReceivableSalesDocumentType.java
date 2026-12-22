// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

/** Posted Sales-sourced Receivables document kinds exposed to bounded reporting reads. */
public enum ReceivableSalesDocumentType {
    /** Posted Sales invoice. */
    INVOICE,
    /** Posted credit note linked to a posted Sales invoice. */
    CREDIT_NOTE,
    /** Posted debit note linked to a posted Sales invoice. */
    DEBIT_NOTE
}