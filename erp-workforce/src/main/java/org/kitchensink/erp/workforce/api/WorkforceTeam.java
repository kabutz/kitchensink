// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.api;

/**
 * Entity-owned fictional team.
 * @param id stable entity-scoped Workforce identifier
 * @param entityId owning legal entity
 * @param reference entity-unique fictional team reference
 * @param name fictional team label
 */
public record WorkforceTeam(long id, long entityId, String reference, String name) {
}