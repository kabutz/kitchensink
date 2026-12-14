// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

/** Entity-owned ledger account. */
public record AccountingAccount(long id, long entityId, String code, String name,
                                AccountType type, Long parentId, boolean active) {}
