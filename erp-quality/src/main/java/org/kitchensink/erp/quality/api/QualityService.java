// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import java.time.Instant;
import java.util.List;
import org.kitchensink.erp.foundation.api.Actor;

/** Entity-scoped commands and queries for nonconformance, CAPA and supplier complaint history. */
public interface QualityService {
    /**
     * Creates a quality record in {@code OPEN} state and appends its creation history and shared audit event.
     * An exact retry using the same type/reference and payload returns the original identifier without adding
     * another event; a different payload using that reference is rejected. CAPAs must reference a same-entity
     * nonconformance. New supplier complaints validate the same-entity supplier through Procurement; a supplier
     * block does not prevent complaint history and this operation performs no Procurement writes.
     *
     * @param actor local administrator with access to the entity
     * @param entityId owning legal entity
     * @param draft type-specific record data
     * @return stable quality record identifier, including on an exact retry
     * @throws IllegalArgumentException for invalid input, a conflicting retry or a missing/foreign CAPA parent
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    long createRecord(Actor actor, long entityId, QualityRecordDraft draft);

    /**
     * Reads one quality record within the selected entity.
     *
     * @param actor recognized local persona with access to the entity
     * @param entityId owning legal entity
     * @param type record category
     * @param recordId record identifier
     * @return current persisted record
     * @throws IllegalArgumentException if the record is missing or belongs to another entity/category
     * @throws SecurityException if the actor cannot access the entity
     */
    QualityRecord record(Actor actor, long entityId, QualityRecordType type, long recordId);

    /**
     * Searches entity-owned records by literal reference, description or source reference.
     * Results are ordered by identifier; concurrent changes can shift pages.
     *
     * @param actor recognized local persona with access to the entity
     * @param entityId owning legal entity
     * @param type record category
     * @param text optional literal search of at most 100 characters
     * @param status optional type-valid lifecycle filter
     * @param page zero-based page from 0 to 1000
     * @param size page size from 1 to 100
     * @return matching records and their page metadata
     * @throws IllegalArgumentException for invalid filters, paging or entity
     * @throws SecurityException if the actor cannot access the entity
     */
    QualityRecordPage search(Actor actor, long entityId, QualityRecordType type, String text,
                             QualityRecordStatus status, int page, int size);

    /**
     * Reads append-only lifecycle history for one record in the selected entity.
     *
     * @param actor recognized local persona with access to the entity
     * @param entityId owning legal entity
     * @param type record category
     * @param recordId record identifier
     * @return history in insertion order
     * @throws IllegalArgumentException if the record is missing or belongs to another entity/category
     * @throws SecurityException if the actor cannot access the entity
     */
    List<QualityHistoryEvent> history(Actor actor, long entityId, QualityRecordType type, long recordId);

    /** Reads one aggregate-only, repeatable Quality source snapshot for nonconformance cases and receipt samples.
     *
     * <p>Case counts use creation instants in {@code [fromInclusive, beforeExclusive)} and current case states
     * from the source snapshot. Result totals add cumulative-count deltas against each plan's immediately
     * preceding result, including predecessors before the interval. Terminal plans are counted once by their
     * terminal result event. Events later than {@code generatedAt} are excluded.</p>
     *
     * @param actor local administrator with access to the entity
     * @param entityId owning legal entity
     * @param fromInclusive inclusive event interval start
     * @param beforeExclusive exclusive event interval end
     * @param generatedAt report event cutoff
     * @return immutable aggregate and current-status snapshot without source-line details
     * @throws IllegalArgumentException for a missing entity or empty/invalid interval
     * @throws IllegalStateException if stored Quality evidence is malformed or inconsistent
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    QualityDefectSnapshot qualityDefectSnapshot(Actor actor, long entityId, Instant fromInclusive,
                                                Instant beforeExclusive, Instant generatedAt);

    /**
     * Applies one allowed type-specific lifecycle transition and appends its event and audit atomically.
     * An exact retry of the latest target status and note is a no-op; an invalid or conflicting repeat is rejected.
     *
     * @param actor local administrator with access to the entity
     * @param entityId owning legal entity
     * @param type record category
     * @param recordId record identifier
     * @param target desired lifecycle status
     * @param note required explanation of at most 240 characters
     * @throws IllegalArgumentException for a missing record, invalid transition or note
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    void transition(Actor actor, long entityId, QualityRecordType type, long recordId,
                    QualityRecordStatus target, String note);
}