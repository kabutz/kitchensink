// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.api;

import java.time.Instant;

/**
 * Planned campaign and deterministic account-segment selection criteria.
 *
 * @param id generated identifier for this campaign
 * @param entityId identifier of the legal entity that owns the campaign
 * @param reference stable reference that is unique among campaigns in the entity
 * @param name display name used to identify the campaign
 * @param targetAccountType optional account-type restriction, or {@code null} to include either type
 * @param status current draft, active, or closed lifecycle state
 * @param memberCount number of accounts in the activated campaign snapshot, or zero before activation
 * @param createdAt instant when the campaign draft was created
 */
public record CrmCampaign(long id, long entityId, String reference, String name,
                          AccountType targetAccountType, CampaignStatus status,
                          int memberCount, Instant createdAt) {}
