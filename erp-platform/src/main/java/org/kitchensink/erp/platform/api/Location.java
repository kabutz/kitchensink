// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

/**
 * An entity-owned operational location.
 * @param id location identifier
 * @param code entity-scoped reference
 * @param name display name
 * @param active whether the location is active
 * @param unitId associated organizational unit, or null if unassigned
 * @param address optional display address, empty if not configured
 */
public record Location(long id, String code, String name, boolean active, Long unitId, String address) {
}
