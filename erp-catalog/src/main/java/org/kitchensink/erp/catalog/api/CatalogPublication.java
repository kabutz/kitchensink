// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.catalog.api;

import java.time.Instant;

/** Channel-specific local catalog publication. */
public record CatalogPublication(long id, long entityId, String code, String name,
                                 CatalogChannel channel, PublicationStatus status, int eligibleSkuCount,
                                 Instant createdAt) {}
