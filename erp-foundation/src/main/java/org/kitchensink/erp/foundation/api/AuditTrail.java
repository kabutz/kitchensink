// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.foundation.api;

/**
 * Contract for appending shared audit events.
 *
 * <p>Implementations must append rather than update or delete existing events and should
 * participate in the caller's transaction so audit history commits with the business change.</p>
 */
public interface AuditTrail {
    /**
     * Appends an audit event for the selected local actor.
     *
     * @param actor selected actor
     * @param description event description, subject to implementation length and privacy limits
     * @throws IllegalArgumentException if the description is invalid
     * @throws SecurityException if the actor is not authorized to append audit events
     */
    void recordAuditEvent(Actor actor, String description);
}
