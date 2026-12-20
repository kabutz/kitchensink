// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.api;

import java.time.Instant;

/**
 * Account details returned by a campaign-segment preview or retained in an activation snapshot.
 *
 * @param accountId identifier of the account represented in this preview or activation snapshot
 * @param accountReference account reference at preview time or when the campaign was activated
 * @param accountName account display name at preview time or when the campaign was activated
 * @param addedAt instant associated with the result; a draft preview reports query time
 */
public record CrmCampaignMember(long accountId, String accountReference, String accountName,
                                Instant addedAt) {}
