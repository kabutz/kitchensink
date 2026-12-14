// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

import org.kitchensink.erp.foundation.api.Actor;

/**
 * Selectable local teaching persona. This is not an authenticated user.
 * @param id stable identifier
 * @param displayName visible name
 * @param role current authorization role
 * @param active whether the persona may be selected or act
 */
public record LocalPersona(String id, String displayName, Actor.Role role, boolean active) {
}
