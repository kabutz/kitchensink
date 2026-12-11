// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.api;

import java.time.Instant;

/** Immutable lifecycle or audit-like history entry for an entity-owned procurement document. */
public record ProcurementHistory(long id, String documentType, long documentId, String status,
                                 String note, String actorId, Instant changedAt) {}
