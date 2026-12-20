// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.treasury.api;

import java.math.BigDecimal;
import java.util.List;

/** Immutable proposal snapshot and optional verified payment or reversal identifiers. */
public record ExecutablePaymentBatchLine(long paymentProposalId, long supplierId,
                                         List<Long> invoiceIds, BigDecimal amount, String currency,
                                         Long payablePaymentId, Long paymentJournalId,
                                         Long reversalJournalId) {
    /**
     * Creates a line with an immutable invoice identifier snapshot.
     * @param paymentProposalId source Payables proposal
     * @param supplierId sole supplier represented by the proposal
     * @param invoiceIds invoice identifiers and immutable source membership
     * @param amount exact proposal total in the given currency
     * @param currency ISO currency code
     * @param payablePaymentId verified Payables payment, or {@code null} before execution
     * @param paymentJournalId verified payment journal, or {@code null} before execution
     * @param reversalJournalId verified reversal journal, or {@code null} before reversal
     */
    public ExecutablePaymentBatchLine {
        invoiceIds = List.copyOf(invoiceIds);
    }
}