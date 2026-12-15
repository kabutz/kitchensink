// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

import java.time.Instant;

/**
 * Metadata for an entity-owned local attachment.
 * @param id attachment identifier
 * @param filename safe display filename
 * @param byteCount content size in bytes
 * @param actorId administrator who uploaded it
 * @param createdAt database transaction timestamp
 * @param archived whether the attachment is withdrawn from downloads
 * @param locationId associated location, or null if unassigned
 */
public record Attachment(long id, String filename, int byteCount, String actorId, Instant createdAt,
                         boolean archived, Long locationId) {
}
