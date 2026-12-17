// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.api;

import java.time.Instant;

/**
 * Entity-owned prospect record, optionally linked to an account after conversion.
 *
 * @param id generated identifier for this lead
 * @param entityId identifier of the legal entity that owns the lead
 * @param reference stable reference that is unique among leads in the entity
 * @param name required prospect or primary-contact name
 * @param organizationName organization name, required for ORGANIZATION leads and empty when omitted
 * @param accountType intended account type if the qualified lead is converted
 * @param email optional validated email address, represented by an empty string when omitted
 * @param phone optional phone number, represented by an empty string when omitted
 * @param source optional origin of the lead, represented by an empty string when omitted
 * @param status current lead lifecycle state; newly created leads start as {@link LeadStatus#NEW}
 * @param convertedAccountId created account identifier after conversion, or {@code null} beforehand
 * @param createdAt instant when the lead was created
 */
public record CrmLead(long id, long entityId, String reference, String name, String organizationName,
                      AccountType accountType, String email, String phone, String source,
                      LeadStatus status, Long convertedAccountId, Instant createdAt) {}
