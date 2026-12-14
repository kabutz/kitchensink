// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.api;

import java.time.Instant;

/** Append-only private account note attributed to a local teaching persona. */
public record CrmNote(long id, long entityId, long accountId, String authorId,
                      String text, Instant createdAt) {}
