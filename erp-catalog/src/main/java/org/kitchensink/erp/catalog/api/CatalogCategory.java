// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.catalog.api;

/** Entity-owned product tree node. */
public record CatalogCategory(long id, long entityId, String code, String name, Long parentId) {}
