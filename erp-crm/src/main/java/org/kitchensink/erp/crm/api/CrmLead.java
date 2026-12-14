// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.api;

import java.time.Instant;

/** Entity-owned prospect record, optionally linked to an account after conversion. */
public record CrmLead(long id, long entityId, String reference, String name, String organizationName,
                      AccountType accountType, String email, String phone, String source,
                      LeadStatus status, Long convertedAccountId, Instant createdAt) {}
