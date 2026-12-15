// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

import java.time.Instant;

/**
 * An entity-scoped local notification.
 * @param id stable notification identifier
 * @param message notification text
 * @param createdAt creation time
 * @param readAt read time, or null until read
 */
public record Notification(long id, String message, Instant createdAt, Instant readAt) {}
