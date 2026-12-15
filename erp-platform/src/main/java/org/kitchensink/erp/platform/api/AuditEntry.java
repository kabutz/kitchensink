// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

import java.time.Instant;

/**
 * Immutable representation of an organization audit event.
 * @param id event identifier
 * @param actorId selected local actor
 * @param description event description
 * @param occurredAt UTC event time
 */
public record AuditEntry(long id, String actorId, String description, Instant occurredAt) {}
