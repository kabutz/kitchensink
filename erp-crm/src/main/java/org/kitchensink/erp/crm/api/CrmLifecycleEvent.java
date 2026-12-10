// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.api;

import java.time.Instant;

/** Immutable actor-attributed state transition event. */
public record CrmLifecycleEvent(String fromStatus, String toStatus, String actorId, Instant occurredAt) {}
