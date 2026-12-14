// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.catalog.api;

import java.time.Instant;

/** Immutable SKU or publication state transition. */
public record CatalogLifecycleEvent(String fromStatus, String toStatus, String actorId, Instant occurredAt) {}
