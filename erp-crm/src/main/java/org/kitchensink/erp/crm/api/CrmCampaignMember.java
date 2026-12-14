// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.api;

import java.time.Instant;

/** Snapshot of a consented account included when a campaign is activated. */
public record CrmCampaignMember(long accountId, String accountReference, String accountName,
                                Instant addedAt) {}
