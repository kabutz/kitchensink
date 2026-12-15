// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.foundation.api;

/**
 * An explicitly selected local demo actor and its authorization.
 *
 * @param id stable local persona identifier
 * @param role actor's local demo role
 */
public record Actor(String id, Role role) {
    /** Supported demo roles. */
    public enum Role {
        /** May change the organization and read the audit trail. */
        ADMIN,
        /** May view the organization. */
        VIEWER
    }
}
