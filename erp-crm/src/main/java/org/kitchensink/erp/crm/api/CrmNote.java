// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.api;

import java.time.Instant;

/**
 * Append-only private account note attributed to a local teaching persona.
 *
 * @param id generated identifier for this note
 * @param entityId identifier of the legal entity that owns the note
 * @param accountId identifier of the account to which the note belongs
 * @param authorId identifier of the local persona that added the note
 * @param text required note body; notes cannot be edited or deleted
 * @param createdAt instant when the note was added
 */
public record CrmNote(long id, long entityId, long accountId, String authorId,
                      String text, Instant createdAt) {}
