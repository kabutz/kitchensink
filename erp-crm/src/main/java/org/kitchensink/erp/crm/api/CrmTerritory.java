// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.api;

/**
 * Entity-owned territory used for account and pipeline organization.
 *
 * @param id generated identifier for this territory
 * @param entityId identifier of the legal entity that owns the territory
 * @param reference stable reference that is unique among territories in the entity
 * @param name display name used to identify the territory
 * @param active whether the territory is currently marked active; new territories are active
 */
public record CrmTerritory(long id, long entityId, String reference, String name, boolean active) {}
