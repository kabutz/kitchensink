// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.time.LocalDate;
import org.kitchensink.erp.foundation.api.Actor;

/** Entity-scoped work-center and routing persistence with a non-reserving capacity preview. */
public interface RoutingService {
    /** Creates a work-center identity.
     *
     * @param actor administrator creating the work center
     * @param entityId owning legal entity
     * @param request normalized reference and display name
     * @return persisted work-center snapshot
     * @throws IllegalArgumentException if the reference already exists in this entity
     * @throws SecurityException if the actor is not an administrator
     */
    WorkCenter createWorkCenter(Actor actor, long entityId, WorkCenterRequest request);

    /** Reads one work center without allowing cross-entity access.
     *
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param workCenterId persisted identifier
     * @return work-center snapshot
     * @throws IllegalArgumentException if the identifier is missing or belongs to another entity
     */
    WorkCenter workCenter(Actor actor, long entityId, long workCenterId);

    /** Searches work centers by literal code/name text with bounded pagination.
     *
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param text optional literal substring
     * @param page zero-based page from 0 through 1000
     * @param size page size from 1 through 100
     * @return bounded immutable page
     */
    WorkCenterPage searchWorkCenters(Actor actor, long entityId, String text, int page, int size);

    /** Creates an immutable effective-dated route and appends its audit event atomically.
     * Exact request-key retries return the original revision; changed replays fail.
     *
     * @param actor administrator creating the revision
     * @param entityId owning legal entity
     * @param request complete stable retry key and route snapshot
     * @return persisted route revision
     * @throws IllegalArgumentException for Catalog/center ownership, duplicate or overlap errors
     * @throws SecurityException if the actor is not an administrator
     */
    RoutingRevision createRoutingRevision(Actor actor, long entityId, RoutingRevisionRequest request);

    /** Reads one route revision within its owning entity.
     *
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param routingRevisionId persisted revision identifier
     * @return immutable route revision
     */
    RoutingRevision routingRevision(Actor actor, long entityId, long routingRevisionId);

    /** Searches by optional SKU and literal revision-code text with bounded pagination.
     *
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param skuId optional Catalog SKU filter
     * @param text optional literal revision-code substring
     * @param page zero-based page from 0 through 1000
     * @param size page size from 1 through 100
     * @return bounded immutable page
     */
    RoutingRevisionPage searchRoutingRevisions(Actor actor, long entityId, Long skuId, String text,
                                               int page, int size);

    /** Selects exactly one route effective on the supplied date.
     *
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param skuId Catalog SKU identifier
     * @param effectiveOn route-selection date
     * @return selected immutable route snapshot
     * @throws IllegalArgumentException if the SKU or effective route is invalid or missing
     */
    RoutingSnapshot effectiveRouting(Actor actor, long entityId, long skuId, LocalDate effectiveOn);

    /** Resolves persisted routes and runs the pure capacity scheduler without reserving capacity.
     *
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param request draft orders and caller-supplied capacity windows
     * @return deterministic schedules and capacity conflicts
     * @throws IllegalArgumentException if Catalog, route, center or request data is invalid
     */
    CapacityPlan previewSchedule(Actor actor, long entityId, RoutingScheduleRequest request);
}