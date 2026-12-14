// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.api;

import java.util.List;
import org.kitchensink.erp.foundation.api.Actor;

/** Public CRM commands and queries for entity-scoped accounts, contacts and addresses. */
public interface CrmService {
    /**
     * Searches accounts by literal reference, name or customer/supplier identifier.
     * Merged accounts remain searchable so old references can be resolved.
     * @param actor persona with access to the selected entity
     * @param entityId owning legal entity
     * @param text literal search text, at most 100 characters
     * @param page zero-based page, 0–1000
     * @param size page size, 1–100
     * @return matching accounts ordered by name and ID
     */
    CrmAccountPage searchAccounts(Actor actor, long entityId, String text, int page, int size);

    /**
     * Reads an account, including a merged account retained for reference resolution.
     * @param actor persona with access to the selected entity
     * @param entityId owning legal entity
     * @param accountId account identifier
     * @return matching account
     */
    CrmAccount account(Actor actor, long entityId, long accountId);

    /**
     * Creates an account. Writes are administrator-only; identifiers are entity-unique.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param reference stable uppercase reference
     * @param name display name
     * @param type organization or person
     * @param parentAccountId optional same-entity parent
     * @param customerIdentifier optional customer identifier
     * @param supplierIdentifier optional supplier identifier
     * @return generated account ID
     */
    long createAccount(Actor actor, long entityId, String reference, String name, AccountType type,
                       Long parentAccountId, String customerIdentifier, String supplierIdentifier);

    /** Renames an unmerged account without changing its stable reference. */
    void renameAccount(Actor actor, long entityId, long accountId, String name);

    /** Changes a same-entity parent, rejecting cycles and merged accounts. */
    void setAccountParent(Actor actor, long entityId, long accountId, Long parentAccountId);

    /** Updates the illustrative credit state using the documented state-transition rules. */
    void setCreditStatus(Actor actor, long entityId, long accountId, CreditStatus status);

    /** Records an explicit marketing-consent decision for an account. */
    void setAccountMarketingConsent(Actor actor, long entityId, long accountId, boolean allowed);

    /** Lists active contacts for an account in stable ID order. */
    List<CrmContact> contacts(Actor actor, long entityId, long accountId);

    /** Creates a contact record without sending any communication. */
    long createContact(Actor actor, long entityId, long accountId, String name, String title,
                       String email, String phone, boolean marketingConsent);

    /** Updates contact details without sending communication or changing consent. */
    void updateContact(Actor actor, long entityId, long accountId, long contactId, String name,
                       String title, String email, String phone);

    /** Changes the contact's marketing-consent flag without sending communication. */
    void setContactMarketingConsent(Actor actor, long entityId, long accountId, long contactId, boolean allowed);

    /** Lists current addresses for an account in stable ID order. */
    List<CrmAddress> addresses(Actor actor, long entityId, long accountId);

    /** Creates a billing, shipping or other address. */
    long createAddress(Actor actor, long entityId, long accountId, AddressType type, String line1,
                       String line2, String city, String region, String postalCode, String countryCode);

    /** Updates an address and stores its prior values as an immutable history entry. */
    void updateAddress(Actor actor, long entityId, long accountId, long addressId, AddressType type,
                       String line1, String line2, String city, String region, String postalCode, String countryCode);

    /** Reads immutable address history in newest-revision-first order. */
    List<CrmAddressHistory> addressHistory(Actor actor, long entityId, long accountId, long addressId);

    /** Returns same-entity possible duplicates based on exact normalized names or identifiers. */
    List<CrmAccount> potentialDuplicates(Actor actor, long entityId, long accountId);

    /**
     * Merges a source account into a target while retaining the source as a searchable alias.
     * Related contacts, addresses and child accounts are reassigned atomically. Replaying the same
     * source-target request, including concurrently, is a no-op; if a competing target has already
     * received the source, the request is rejected without additional merge effects.
     */
    void mergeAccounts(Actor actor, long entityId, long sourceAccountId, long targetAccountId);
}
