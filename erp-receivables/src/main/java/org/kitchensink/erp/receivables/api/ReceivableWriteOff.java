// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** Posted write-off that reduced a posted invoice open balance. */
public record ReceivableWriteOff(long id, long entityId, String reference, String sourceKey,
                                 long invoiceId, long accountId, String accountReference,
                                 String accountName, String currency, LocalDate writeOffDate,
                                 BigDecimal amount, String reason, long journalId,
                                 Instant createdAt) {}
