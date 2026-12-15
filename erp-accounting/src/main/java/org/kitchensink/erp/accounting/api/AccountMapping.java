// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

/**
 * Entity-scoped mapping from a posting role to one active ledger account.
 * @param entityId owning legal entity
 * @param role business posting role
 * @param accountId mapped ledger account identifier
 * @param accountCode snapshot of the account code at read time
 * @param accountName snapshot of the account name at read time
 * @param accountType snapshot of the account type at read time
 */
public record AccountMapping(long entityId, AccountRole role, long accountId, String accountCode,
                             String accountName, AccountType accountType) {
}
