// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.api;

/**
 * Entity-scoped organization or person with stable external references.
 *
 * @param id generated identifier for this account
 * @param entityId identifier of the legal entity that owns the account
 * @param reference stable reference that is unique among accounts in the entity
 * @param name current display name of the organization or person
 * @param type whether the account represents an organization or a person
 * @param parentAccountId identifier of the same-entity parent, or {@code null} when there is no parent
 * @param customerIdentifier optional entity-unique customer identifier, or {@code null} when absent
 * @param supplierIdentifier optional entity-unique supplier identifier, or {@code null} when absent
 * @param creditStatus illustrative credit-review state; new accounts start {@link CreditStatus#UNASSESSED}
 * @param marketingConsent whether explicit marketing consent is recorded for the account; false by default
 * @param mergedIntoAccountId target account identifier after a merge, or {@code null} while unmerged
 */
public record CrmAccount(long id, long entityId, String reference, String name, AccountType type,
                         Long parentAccountId, String customerIdentifier, String supplierIdentifier,
                         CreditStatus creditStatus, boolean marketingConsent, Long mergedIntoAccountId) {}
