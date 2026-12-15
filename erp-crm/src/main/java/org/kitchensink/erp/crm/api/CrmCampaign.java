// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.api;

import java.time.Instant;

/** Planned campaign and deterministic account-segment selection criteria. */
public record CrmCampaign(long id, long entityId, String reference, String name,
                          AccountType targetAccountType, CampaignStatus status,
                          int memberCount, Instant createdAt) {}
