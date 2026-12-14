// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

/**
 * An organizational unit within one legal entity.
 * @param id unit identifier
 * @param code entity-scoped reference
 * @param name display name
 * @param parentId parent unit identifier, or null for a top-level unit
 * @param active whether the unit is active
 */
public record OrganizationUnit(long id, String code, String name, Long parentId, boolean active) {
}
