// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.api;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Asset-register preview close; does not close an Accounting fiscal period.
 * @param id stable entity-scoped close identifier
 * @param entityId owning legal entity
 * @param periodStartsOn first day of month
 * @param periodEndsOn last day of month
 * @param reason register-close rationale
 * @param idempotencyKey exact request replay key
 * @param status always CLOSED_PREVIEW; not an Accounting close
 * @param createdAt register close instant
 */
public record AssetPeriodClose(long id, long entityId, LocalDate periodStartsOn, LocalDate periodEndsOn,
                               String reason, String idempotencyKey, String status, Instant createdAt) {
}