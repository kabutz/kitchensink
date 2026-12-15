// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.api;

/** Entity-scoped organization or person with stable external references. */
public record CrmAccount(long id, long entityId, String reference, String name, AccountType type,
                         Long parentAccountId, String customerIdentifier, String supplierIdentifier,
                         CreditStatus creditStatus, boolean marketingConsent, Long mergedIntoAccountId) {}
