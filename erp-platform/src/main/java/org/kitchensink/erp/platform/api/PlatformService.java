// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.foundation.api.AuditTrail;
import java.util.List;
import java.util.Optional;
import java.time.LocalDate;

/** Operations on the local fictional organization. */
public interface PlatformService extends AuditTrail {
    /**
     * Lists local teaching personas, including inactive entries.
     * @return personas ordered by identifier
     */
    List<LocalPersona> localPersonas();

    /**
     * Searches registered personas by literal, case-insensitive ID, name or role.
     * Results are ordered by ID; concurrent changes can shift pages.
     * @param actor administrator
     * @param text literal search text of at most 100 characters
     * @param status active-state filter
     * @param page zero-based page, at most 1000
     * @param size page size from 1 to 100
     * @return matching personas and whether another accessible page exists
     * @throws IllegalArgumentException for invalid filters or paging
     * @throws SecurityException if actor is not an administrator
     */
    LocalPersonaPage searchLocalPersonas(Actor actor, String text, LocalPersonaStatus status, int page, int size);

    /**
     * Searches active, freely selectable teaching personas by literal ID, name or role.
     * This is not authentication. Concurrent changes may shift pages.
     * @param text literal, case-insensitive search text of at most 100 characters
     * @param page zero-based page, at most 1000
     * @param size page size from 1 to 100
     * @return matching personas and whether another page exists
     * @throws IllegalArgumentException for invalid filters or paging
     */
    LocalPersonaPage searchSelectablePersonas(String text, int page, int size);

    /**
     * Finds an active teaching persona by identifier.
     * @param id persona identifier
     * @return active persona
     * @throws IllegalArgumentException if the persona is unknown or inactive
     */
    LocalPersona selectablePersona(String id);

    /**
     * Resolves a selectable local persona into its actor context.
     * @param id persona identifier
     * @return actor with its persisted role
     * @throws IllegalArgumentException if the persona does not exist or is inactive
     */
    Actor localActor(String id);

    /**
     * Creates an active teaching persona with a permanent identifier. Administrators have access to all
     * entities; viewers initially have access only to the default entity.
     * @param actor administrator
     * @param id identifier of 1–40 lowercase ASCII letters, digits, hyphens or underscores
     * @param displayName nonblank name of at most 80 characters after trimming
     * @param role ADMIN or VIEWER
     * @throws IllegalArgumentException for invalid or duplicate input
     * @throws SecurityException if actor is not an administrator
     */
    void createLocalPersona(Actor actor, String id, String displayName, Actor.Role role);

    /**
     * Renames a persona without changing its identifier or notification history.
     * Repeating the normalized name is a no-op; changes and audit are atomic.
     * @param actor administrator
     * @param personaId registered persona
     * @param displayName nonblank name of at most 80 characters after trimming
     * @throws IllegalArgumentException for a missing persona or invalid name
     * @throws SecurityException if actor is not an administrator
     */
    void renameLocalPersona(Actor actor, String personaId, String displayName);

    /**
     * Activates or deactivates a persona without deleting history or memberships.
     * The original admin and viewer personas cannot be deactivated.
     * Repeating the current state is a no-op; changes and audit are atomic.
     * @param actor administrator
     * @param personaId registered persona
     * @param active desired state
     * @throws IllegalArgumentException for a missing or protected persona
     * @throws SecurityException if actor is not an administrator
     */
    void setLocalPersonaActive(Actor actor, String personaId, boolean active);

    /**
     * Changes a persona's role while preserving its existing viewer memberships.
     * Demotion ensures default-entity membership. Original personas are protected;
     * inactive personas can be changed. Repeating the role is a no-op.
     * Changes and audit participate in the caller's transaction.
     * @param actor administrator
     * @param personaId registered persona
     * @param role desired role
     * @throws IllegalArgumentException for a missing persona, null role or protected role change
     * @throws SecurityException if actor is not an administrator
     */
    void setLocalPersonaRole(Actor actor, String personaId, Actor.Role role);

    /**
     * Checks a viewer's entity membership.
     * @param actor administrator
     * @param entityId existing entity
     * @param personaId existing viewer identifier
     * @return true if the viewer has access
     * @throws IllegalArgumentException for a missing entity or non-viewer persona
     * @throws SecurityException if actor is not an administrator
     */
    boolean personaHasEntityAccess(Actor actor, long entityId, String personaId);

    /**
     * Grants or revokes a viewer's access. Default-entity access is permanent.
     * Repeating the current state is a no-op; changes and audit are atomic.
     * @param actor administrator
     * @param entityId existing entity
     * @param personaId existing viewer identifier
     * @param allowed desired membership
     * @throws IllegalArgumentException for a missing entity, non-viewer, or default-entity revocation
     * @throws SecurityException if actor is not an administrator
     */
    void setPersonaEntityAccess(Actor actor, long entityId, String personaId, boolean allowed);

    /**
     * Creates the optional fictional platform sample entity once, or returns
     * the previously created entity without changing it. The fixture and its
     * audit records join the caller's transaction.
     * @param actor administrator
     * @return sample entity identifier
     * @throws IllegalArgumentException if the sample entity reference is already used by another entity
     * @throws SecurityException if actor is not an administrator
     */
    long createPlatformSample(Actor actor);

    /**
     * Reads the organization name.
     * @return the current name
     */
    String organizationName();

    /**
     * Changes the organization name and appends an audit record atomically.
     * @param actor selected demo actor, required to be an administrator
     * @param name nonblank name of at most 200 characters
     * @throws IllegalArgumentException when the name is invalid
     * @throws SecurityException when the actor is not an administrator
     */
    void rename(Actor actor, String name);

    /**
     * Reads the audit trail.
     * @param actor selected demo administrator
     * @return newest entries first
     * @throws SecurityException when the actor is not an administrator
     */
    List<AuditEntry> audit(Actor actor);

    /**
     * Appends an audit event for a collaborating business module.
     * Participates in the caller's transaction so the event commits with the
     * business change.
     * @param actor selected administrator
     * @param description nonblank event text of at most 500 characters; do not include contact details
     * @throws IllegalArgumentException for invalid text
     * @throws SecurityException if actor is not an administrator
     */
    @Override
    void recordAuditEvent(Actor actor, String description);

    /**
     * Searches audit descriptions using a case-insensitive literal substring.
     * Pagination is zero-based and ordered by newest event ID first; concurrent
     * inserts can shift later pages.
     * @param actor selected demo administrator
     * @param text literal search text, at most 100 characters; empty matches all
     * @param page zero-based page, at most 1000
     * @param size page size from 1 to 100
     * @return matching entries and whether another page within the limit exists
     * @throws IllegalArgumentException if search or pagination is invalid
     * @throws SecurityException when the actor is not an administrator
     */
    AuditPage searchAudit(Actor actor, String text, int page, int size);

    /**
     * Searches audit descriptions and actor identifiers using literal, case-insensitive
     * substrings, before pagination. Concurrent inserts may shift later pages.
     * @param actor selected demo administrator
     * @param text description text, at most 100 characters
     * @param actorText actor identifier text, at most 40 characters; empty matches all
     * @param page zero-based page, at most 1000
     * @param size page size from 1 to 100
     * @return matching immutable page
     * @throws IllegalArgumentException if filters or pagination are invalid
     * @throws SecurityException when the actor is not an administrator
     */
    AuditPage searchAudit(Actor actor, String text, String actorText, int page, int size);

    /**
     * Synchronously snapshots entity configuration counts and audits the completed run.
     * The snapshot and audit participate in the caller's transaction.
     * For standalone execution with failure history, use {@link PlatformJobRunner}.
     * @param actor local administrator
     * @param entityId owning entity
     * @throws IllegalArgumentException if the entity does not exist
     * @throws SecurityException if actor is not the local administrator
     */
    void runConfigurationSnapshot(Actor actor, long entityId);

    /**
     * Lists completed configuration snapshots for one entity, newest first.
     * Concurrent runs may shift later pages.
     * @param actor local administrator
     * @param entityId owning entity
     * @param page zero-based page, at most 1000
     * @param size page size from 1 to 100
     * @return immutable page and whether another accessible page exists
     * @throws IllegalArgumentException for invalid pagination or a missing entity
     * @throws SecurityException if actor is not the local administrator
     */
    ConfigurationSnapshotPage configurationSnapshots(Actor actor, long entityId, int page, int size);

    /**
     * Compares two stored snapshots in the same entity without writing job history or audit.
     * Every delta is the newer snapshot's count minus the older snapshot's count. Equal IDs
     * are allowed and produce the same snapshot on both sides with zero deltas.
     * @param actor local administrator
     * @param entityId owning entity
     * @param olderSnapshotId ID of the older input snapshot
     * @param newerSnapshotId ID of the newer input snapshot
     * @return both persisted snapshots and their signed count deltas
     * @throws IllegalArgumentException if either ID is invalid or not stored in the entity
     * @throws SecurityException if actor is not the local administrator
     */
    ConfigurationSnapshotComparison compareConfigurationSnapshots(Actor actor, long entityId,
                                                                    long olderSnapshotId, long newerSnapshotId);

    /**
     * Checks whether an entity has an open fiscal period and an active location.
     * A failed check is a recorded result, not an exception; the history and audit
     * participate in the caller's transaction.
     * For standalone execution with failure history, use {@link PlatformJobRunner}.
     * @param actor local administrator
     * @param entityId owning entity
     * @return true if both requirements are met
     * @throws IllegalArgumentException if the entity does not exist
     * @throws SecurityException if actor is not the local administrator
     */
    boolean runConfigurationReadiness(Actor actor, long entityId);

    /**
     * Lists passed and failed readiness checks, newest first. Concurrent runs may shift pages.
     * @param actor local administrator
     * @param entityId owning entity
     * @param page zero-based page, at most 1000
     * @param size page size from 1 to 100
     * @return immutable page and whether another accessible page exists
     * @throws IllegalArgumentException for invalid pagination or a missing entity
     * @throws SecurityException if actor is not the local administrator
     */
    ConfigurationReadinessPage configurationReadinessHistory(Actor actor, long entityId, int page, int size);

    /**
     * Filters readiness outcomes before pagination, newest first. Concurrent runs may shift pages.
     * @param actor local administrator
     * @param entityId owning entity
     * @param status outcome filter
     * @param page zero-based page, at most 1000
     * @param size page size from 1 to 100
     * @return matching immutable page
     * @throws IllegalArgumentException for invalid filters, pagination or a missing entity
     * @throws SecurityException if actor is not the local administrator
     */
    ConfigurationReadinessPage configurationReadinessHistory(Actor actor, long entityId, ReadinessStatus status, int page, int size);

    /**
     * Records a job execution failure observed after its transaction has failed.
     * The record and audit commit in a separate transaction. No exception details
     * are persisted; callers must log a safe diagnostic reference. Recording may itself fail.
     * @param actor local administrator
     * @param entityId owning entity
     * @param jobType job that failed
     * @param reference unique diagnostic reference, shared with the caller's log
     * @throws IllegalArgumentException for a missing entity, job type or reference
     * @throws SecurityException if actor is not an administrator
     */
    void recordJobExecutionFailure(Actor actor, long entityId, PlatformJobType jobType, java.util.UUID reference);

    /**
     * Lists recorded execution failures for an entity, newest first.
     * Concurrent records may shift pages.
     * @param actor local administrator
     * @param entityId owning entity
     * @param page zero-based page, at most 1000
     * @param size page size from 1 to 100
     * @return immutable page and whether another accessible page exists
     * @throws IllegalArgumentException for invalid pagination or a missing entity
     * @throws SecurityException if actor is not an administrator
     */
    JobExecutionFailurePage jobExecutionFailures(Actor actor, long entityId, int page, int size);

    /**
     * Filters recorded execution failures by job before pagination, newest first.
     * Concurrent records may shift pages.
     * @param actor local administrator
     * @param entityId owning entity
     * @param jobType job type, or null to include every type
     * @param page zero-based page, at most 1000
     * @param size page size from 1 to 100
     * @return matching immutable page
     * @throws IllegalArgumentException for invalid pagination or a missing entity
     * @throws SecurityException if actor is not the local administrator
     */
    JobExecutionFailurePage jobExecutionFailures(Actor actor, long entityId, PlatformJobType jobType, int page, int size);

    /**
     * Searches failure diagnostic references and optionally filters by job type before
     * pagination. Legacy records without references match only an empty reference filter.
     * Concurrent records may shift pages.
     * @param actor local administrator
     * @param entityId owning entity
     * @param referenceText case-insensitive literal reference substring, at most 36 characters
     * @param jobType job type, or null to include every type
     * @param page zero-based page, at most 1000
     * @param size page size from 1 to 100
     * @return matching immutable page
     * @throws IllegalArgumentException for invalid filters, pagination or a missing entity
     * @throws SecurityException if actor is not the local administrator
     */
    JobExecutionFailurePage searchJobExecutionFailures(Actor actor, long entityId, String referenceText,
                                                       PlatformJobType jobType, int page, int size);

    /**
     * Stores a bounded attachment in the entity's database and audits the upload.
     * @param actor local administrator
     * @param entityId owning entity
     * @param filename 1–120 ASCII letters, digits, dot, underscore or hyphen, without consecutive dots
     * @param content 1–1048576 bytes
     * @throws IllegalArgumentException for invalid content, filename or missing entity
     * @throws SecurityException if actor is not the local administrator
     */
    void addAttachment(Actor actor, long entityId, String filename, byte[] content);

    /**
     * Lists attachment metadata in an accessible entity, newest first.
     * Concurrent uploads can shift later pages.
     * @param actor recognized local persona
     * @param entityId owning entity
     * @param page zero-based page, at most 1000
     * @param size page size from 1 to 100
     * @return immutable page and whether another accessible page exists
     * @throws IllegalArgumentException for invalid pagination or a missing entity
     * @throws SecurityException for an unrecognized actor or inaccessible entity
     */
    AttachmentPage attachments(Actor actor, long entityId, int page, int size);

    /**
     * Searches attachment filenames by case-insensitive literal substring.
     * Concurrent uploads can shift later pages.
     * @param actor recognized local persona
     * @param entityId owning entity
     * @param text literal search text of at most 100 characters
     * @param page zero-based page, at most 1000
     * @param size page size from 1 to 100
     * @return matching metadata and whether another accessible page exists
     * @throws IllegalArgumentException for invalid search, pagination or a missing entity
     * @throws SecurityException for an unrecognized actor or inaccessible entity
     */
    AttachmentPage searchAttachments(Actor actor, long entityId, String text, int page, int size);

    /**
     * Searches entity attachment filenames and archive status before pagination.
     * @param actor recognized local persona
     * @param entityId owning entity
     * @param text literal search text of at most 100 characters
     * @param status archive status filter
     * @param page zero-based page, at most 1000
     * @param size page size from 1 to 100
     * @return matching metadata and whether another page exists
     * @throws IllegalArgumentException for invalid filters, pagination or a missing entity
     * @throws SecurityException for an unrecognized actor or inaccessible entity
     */
    AttachmentPage searchAttachments(Actor actor, long entityId, String text, AttachmentStatus status, int page, int size);

    /**
     * Reads one non-archived attachment in an accessible entity.
     * @param actor recognized local persona
     * @param entityId owning entity
     * @param attachmentId attachment identifier
     * @return filename and defensively copied bytes
     * @throws IllegalArgumentException for a missing or archived entity-owned attachment
     * @throws SecurityException for an unrecognized actor or inaccessible entity
     */
    AttachmentContent attachment(Actor actor, long entityId, long attachmentId);

    /**
     * Archives or restores an attachment; archived files remain in history but cannot be downloaded.
     * Repeating the current state is a no-op.
     * @param actor local administrator
     * @param entityId owning entity
     * @param attachmentId attachment identifier
     * @param archived desired state
     * @throws IllegalArgumentException for a missing entity-owned attachment
     * @throws SecurityException if actor is not the local administrator
     */
    void setAttachmentArchived(Actor actor, long entityId, long attachmentId, boolean archived);

    /**
     * Assigns an attachment to a location in the same entity, or clears the assignment.
     * Archived attachments and inactive locations can be assigned; repeating the value is a no-op.
     * @param actor local administrator
     * @param entityId owning entity
     * @param attachmentId attachment identifier
     * @param locationId location identifier, or null to clear the assignment
     * @throws IllegalArgumentException for a missing entity-owned attachment or location
     * @throws SecurityException if actor is not the local administrator
     */
    void assignAttachmentLocation(Actor actor, long entityId, long attachmentId, Long locationId);

    /**
     * Lists attachments assigned to a specific location, newest first, including archived entries.
     * Concurrent changes can shift later pages.
     * @param actor recognized local persona
     * @param entityId owning entity
     * @param locationId location identifier
     * @param page zero-based page, at most 1000
     * @param size page size from 1 to 100
     * @return matching metadata and whether another accessible page exists
     * @throws IllegalArgumentException for a missing entity-owned location or invalid pagination
     * @throws SecurityException for an unrecognized actor or inaccessible entity
     */
    AttachmentPage locationAttachments(Actor actor, long entityId, long locationId, int page, int size);

    /**
     * Lists attachments at an entity-owned location filtered by archive status.
     * @param actor recognized local persona
     * @param entityId owning entity
     * @param locationId location identifier
     * @param status archive status filter
     * @param page zero-based page, at most 1000
     * @param size page size from 1 to 100
     * @return matching metadata and whether another page exists
     * @throws IllegalArgumentException for a missing location or invalid filter or pagination
     * @throws SecurityException for an unrecognized actor or inaccessible entity
     */
    AttachmentPage locationAttachments(Actor actor, long entityId, long locationId, AttachmentStatus status, int page, int size);

    /**
     * Searches filenames and archive status at an entity-owned location before pagination.
     * Concurrent changes may shift later pages.
     * @param actor recognized local persona
     * @param entityId owning entity
     * @param locationId location identifier
     * @param text case-insensitive literal filename substring of at most 100 characters
     * @param status archive status filter
     * @param page zero-based page, at most 1000
     * @param size page size from 1 to 100
     * @return matching immutable metadata page
     * @throws IllegalArgumentException for a missing location or invalid filters or pagination
     * @throws SecurityException for an unrecognized actor or inaccessible entity
     */
    AttachmentPage searchLocationAttachments(Actor actor, long entityId, long locationId, String text,
                                             AttachmentStatus status, int page, int size);

    /**
     * Lists entities available to the selected local persona.
     * @param actor selected local demo persona
     * @return entities ordered by reference
     * @throws SecurityException for an unrecognized actor
     */
    List<LegalEntity> legalEntities(Actor actor);

    /**
     * Searches entities accessible to the actor by literal code, name or currency.
     * Results are ordered by code; concurrent changes can shift pages.
     * @param actor active registered persona
     * @param text literal, case-insensitive search text of at most 100 characters
     * @param page zero-based page, at most 1000
     * @param size page size from 1 to 100
     * @return matching accessible entities and whether another page exists
     * @throws IllegalArgumentException for invalid filters or paging
     * @throws SecurityException for an unrecognized actor
     */
    LegalEntityPage searchLegalEntities(Actor actor, String text, int page, int size);

    /**
     * Resolves a selected entity for a local persona.
     * @param actor selected local demo persona
     * @param id entity identifier
     * @return existing entity
     * @throws IllegalArgumentException if the entity does not exist
     * @throws SecurityException for an unrecognized actor or inaccessible entity
     */
    LegalEntity legalEntity(Actor actor, long id);

    /**
     * Creates an entity and audit event in one transaction.
     * @param actor local administrator
     * @param code unique reference, uppercase letters, digits or hyphens, 1–20 characters
     * @param name nonblank display name, at most 120 characters after trimming
     * @param currency functional currency, EUR, GBP or USD
     * @throws IllegalArgumentException for invalid input or a duplicate reference
     * @throws SecurityException if the actor is not the local administrator
     */
    void createLegalEntity(Actor actor, String code, String name, String currency);

    /**
     * Renames an existing entity and audits the change atomically.
     * The entity reference and functional currency remain unchanged.
     * @param actor local administrator
     * @param entityId existing entity identifier
     * @param name nonblank display name, at most 120 characters after trimming
     * @throws IllegalArgumentException for invalid input or missing entity
     * @throws SecurityException if actor is not the local administrator
     */
    void renameLegalEntity(Actor actor, long entityId, String name);

    /**
     * Reads the entity's display time zone; existing and new entities default to UTC.
     * @param actor recognized local persona
     * @param entityId existing entity
     * @return UTC or an IANA region ID
     * @throws IllegalArgumentException if the entity does not exist
     * @throws SecurityException for an unrecognized actor or inaccessible entity
     */
    String entityTimeZone(Actor actor, long entityId);

    /**
     * Changes the display time zone, recording the change atomically.
     * Existing event instants are not changed. Reapplying the same zone is a no-op.
     * @param actor local administrator
     * @param entityId existing entity
     * @param timeZone UTC or an available IANA region ID
     * @throws IllegalArgumentException if the entity or time zone is invalid
     * @throws SecurityException if actor is not the local administrator
     */
    void setEntityTimeZone(Actor actor, long entityId, String timeZone);

    /**
     * Reads the default page size for entity-scoped lists.
     * @param actor recognized local persona
     * @param entityId accessible entity
     * @return configured page size
     * @throws IllegalArgumentException if the entity does not exist
     * @throws SecurityException for an unrecognized actor or inaccessible entity
     */
    int entityPageSize(Actor actor, long entityId);

    /**
     * Changes the default page size for entity-scoped lists. Repeating the
     * existing value is a no-op; changes and audit commit together.
     * @param actor local administrator
     * @param entityId existing entity
     * @param pageSize one of 5, 10, 20 or 50
     * @throws IllegalArgumentException if the entity or page size is invalid
     * @throws SecurityException if actor is not an administrator
     */
    void setEntityPageSize(Actor actor, long entityId, int pageSize);

    /**
     * Checks whether the local viewer can access an entity.
     * @param actor local administrator
     * @param entityId existing entity
     * @return whether the viewer has membership
     * @throws IllegalArgumentException if the entity does not exist
     * @throws SecurityException if actor is not the local administrator
     */
    boolean viewerHasEntityAccess(Actor actor, long entityId);

    /**
     * Grants or revokes the viewer's membership; repeated requests are no-ops.
     * Viewer access to the default entity cannot be revoked.
     * @param actor local administrator
     * @param entityId existing entity
     * @param allowed desired membership
     * @throws IllegalArgumentException for a missing entity or attempted default-entity revocation
     * @throws SecurityException if actor is not the local administrator
     */
    void setViewerEntityAccess(Actor actor, long entityId, boolean allowed);

    /**
     * Lists the organizational units of an accessible entity.
     * @param actor recognized local persona
     * @param entityId owning entity
     * @return units ordered by reference, with parent identifiers
     * @throws IllegalArgumentException if the entity does not exist
     * @throws SecurityException for an unrecognized actor or inaccessible entity
     */
    List<OrganizationUnit> organizationUnits(Actor actor, long entityId);

    /**
     * Searches entity units by literal, case-insensitive code or name.
     * Results are ordered by code; concurrent edits can shift pages.
     * @param actor recognized local persona
     * @param entityId accessible entity
     * @param text literal search text of at most 100 characters
     * @param status active-state filter
     * @param page zero-based page, at most 1000
     * @param size page size from 1 to 100
     * @return matching units and whether another accessible page exists
     * @throws IllegalArgumentException for invalid filters, paging or missing entity
     * @throws SecurityException for an unrecognized actor or inaccessible entity
     */
    OrganizationUnitPage searchOrganizationUnits(Actor actor, long entityId, String text,
                                                   OrganizationUnitStatus status, int page, int size);

    /**
     * Creates an organizational unit, optionally under another unit in the same entity.
     * @param actor local administrator
     * @param entityId owning entity
     * @param code per-entity reference of 1–20 uppercase letters, digits or hyphens
     * @param name nonblank display name of at most 120 characters after trimming
     * @param parentId parent unit identifier, or null for top level
     * @throws IllegalArgumentException for invalid input, duplicate code or missing entity or parent
     * @throws SecurityException if actor is not the local administrator
     */
    void createOrganizationUnit(Actor actor, long entityId, String code, String name, Long parentId);

    /**
     * Moves an organizational unit within its entity; a unit cannot become its own ancestor.
     * Repeating the current parent is a no-op.
     * @param actor local administrator
     * @param entityId owning entity
     * @param unitId unit to move
     * @param parentId new parent identifier, or null for top level
     * @throws IllegalArgumentException for missing units or an invalid parent relationship
     * @throws SecurityException if actor is not the local administrator
     */
    void moveOrganizationUnit(Actor actor, long entityId, long unitId, Long parentId);

    /**
     * Renames an organizational unit, preserving its reference and parent.
     * Repeating the current name is a no-op.
     * @param actor local administrator
     * @param entityId owning entity
     * @param unitId unit identifier
     * @param name nonblank display name of at most 120 characters after trimming
     * @throws IllegalArgumentException for invalid input or missing entity-owned unit
     * @throws SecurityException if actor is not the local administrator
     */
    void renameOrganizationUnit(Actor actor, long entityId, long unitId, String name);

    /**
     * Activates or deactivates an organizational unit without changing its hierarchy.
     * Repeating the current state is a no-op; child statuses are independent.
     * @param actor local administrator
     * @param entityId owning entity
     * @param unitId unit identifier
     * @param active desired state
     * @throws IllegalArgumentException if the entity-owned unit is missing
     * @throws SecurityException if actor is not the local administrator
     */
    void setOrganizationUnitActive(Actor actor, long entityId, long unitId, boolean active);

    /**
     * Lists locations owned by an entity.
     * @param actor recognized local persona
     * @param entityId existing entity
     * @return locations ordered by code
     * @throws IllegalArgumentException if the entity does not exist
     * @throws SecurityException for an unrecognized actor or inaccessible entity
     */
    List<Location> locations(Actor actor, long entityId);

    /**
     * Searches entity locations by literal, case-insensitive code, name or address.
     * Results are ordered by code; concurrent edits can shift pages.
     * @param actor recognized local persona
     * @param entityId accessible entity
     * @param text literal search text of at most 100 characters
     * @param status active-state filter
     * @param page zero-based page, at most 1000
     * @param size page size from 1 to 100
     * @return matching locations and whether another accessible page exists
     * @throws IllegalArgumentException for invalid filters, paging or missing entity
     * @throws SecurityException for an unrecognized actor or inaccessible entity
     */
    LocationPage searchLocations(Actor actor, long entityId, String text, LocationStatus status, int page, int size);

    /**
     * Creates an entity-owned location and records its audit event atomically.
     * @param actor local administrator
     * @param entityId existing entity
     * @param code unique per-entity reference of 1–20 uppercase letters, digits or hyphens
     * @param name nonblank display name of at most 120 characters after trimming
     * @throws IllegalArgumentException for invalid input, missing entity or duplicate code
     * @throws SecurityException if actor is not the local administrator
     */
    void createLocation(Actor actor, long entityId, String code, String name);

    /**
     * Renames a location, preserving its reference and status.
     * @param actor local administrator
     * @param entityId owning entity
     * @param locationId location identifier
     * @param name nonblank display name of at most 120 characters after trimming
     * @throws IllegalArgumentException for invalid input or missing entity-owned location
     * @throws SecurityException if actor is not the local administrator
     */
    void renameLocation(Actor actor, long entityId, long locationId, String name);

    /**
     * Activates or deactivates an entity-owned location; repeating the state is a no-op.
     * @param actor local administrator
     * @param entityId owning entity
     * @param locationId location identifier
     * @param active desired state
     * @throws IllegalArgumentException if the entity-owned location is missing
     * @throws SecurityException if actor is not the local administrator
     */
    void setLocationActive(Actor actor, long entityId, long locationId, boolean active);

    /**
     * Assigns a location to an organizational unit in its entity, or clears the assignment.
     * Unit and location status do not affect assignment; repeated values are no-ops.
     * @param actor local administrator
     * @param entityId owning entity
     * @param locationId location identifier
     * @param unitId unit identifier, or null to clear the assignment
     * @throws IllegalArgumentException for a missing entity-owned location or unit
     * @throws SecurityException if actor is not the local administrator
     */
    void assignLocationUnit(Actor actor, long entityId, long locationId, Long unitId);

    /**
     * Sets or clears a location's display address; repeating the normalized value is a no-op.
     * @param actor local administrator
     * @param entityId owning entity
     * @param locationId location identifier
     * @param address address of at most 240 characters after trimming; empty clears it
     * @throws IllegalArgumentException for invalid input or missing entity-owned location
     * @throws SecurityException if actor is not the local administrator
     */
    void setLocationAddress(Actor actor, long entityId, long locationId, String address);

    /**
     * Sends a local-only notification, recording an audit event atomically.
     * @param actor administrator sending the notification
     * @param entityId existing recipient entity
     * @param recipient active registered local persona identifier; recipient membership is checked on reading
     * @param message nonblank text, at most 240 characters after trimming
     * @throws IllegalArgumentException for invalid input or missing entity
     * @throws SecurityException if the actor is not an administrator
     */
    void sendNotification(Actor actor, long entityId, String recipient, String message);

    /**
     * Lists the recipient's latest notifications for one entity.
     * @param actor recognized local persona
     * @param entityId existing entity
     * @return up to 100 newest notifications
     * @throws IllegalArgumentException if the entity does not exist
     * @throws SecurityException for an unrecognized actor or inaccessible entity
     */
    List<Notification> inbox(Actor actor, long entityId);

    /**
     * Counts all unread notifications for the current recipient in one accessible entity.
     * This count is exact and is not limited by the 100-message inbox page.
     * @param actor recognized local persona
     * @param entityId existing entity accessible to the actor
     * @return exact unread notification total for this actor and entity
     * @throws IllegalArgumentException if the entity does not exist
     * @throws SecurityException for an unrecognized actor or inaccessible entity
     */
    long unreadNotificationCount(Actor actor, long entityId);

    /**
     * Searches the current recipient's notifications in one entity by literal message text.
     * Results are newest first; concurrent inserts can shift later pages.
     * @param actor recognized local persona
     * @param entityId existing entity
     * @param text case-insensitive literal search text of at most 100 characters
     * @param page zero-based page, at most 1000
     * @param size page size from 1 to 100
     * @return matching notifications and whether another accessible page exists
     * @throws IllegalArgumentException for invalid search, page or missing entity
     * @throws SecurityException for an unrecognized actor or inaccessible entity
     */
    NotificationPage searchNotifications(Actor actor, long entityId, String text, int page, int size);

    /**
     * Searches the current recipient's notifications by literal text and read state.
     * Results are newest first; concurrent changes can shift later pages.
     * @param actor recognized local persona
     * @param entityId existing entity
     * @param text case-insensitive literal search text of at most 100 characters
     * @param readStatus read-state filter
     * @param page zero-based page, at most 1000
     * @param size page size from 1 to 100
     * @return matching notifications and whether another accessible page exists
     * @throws IllegalArgumentException for invalid search, filter, page or missing entity
     * @throws SecurityException for an unrecognized actor or inaccessible entity
     */
    NotificationPage searchNotifications(Actor actor, long entityId, String text,
                                         NotificationReadStatus readStatus, int page, int size);

    /**
     * Marks a notification read, idempotently; ownership and entity must match.
     * @param actor recognized recipient persona
     * @param entityId selected existing entity
     * @param notificationId notification identifier
     * @throws IllegalArgumentException if the entity or owned notification does not exist
     * @throws SecurityException for an unrecognized actor or inaccessible entity
     */
    void markNotificationRead(Actor actor, long entityId, long notificationId);

    /**
     * Lists number series in the selected entity.
     * @param actor administrator
     * @param entityId existing entity
     * @return series ordered by code
     * @throws SecurityException if actor is not an administrator
     * @throws IllegalArgumentException if the entity does not exist
     */
    List<NumberSeries> numberSeries(Actor actor, long entityId);

    /**
     * Searches entity series by literal, case-insensitive code or prefix.
     * Results are ordered by code; concurrent creations can shift pages.
     * @param actor administrator
     * @param entityId accessible entity
     * @param text literal search text of at most 100 characters
     * @param page zero-based page, at most 1000
     * @param size page size from 1 to 100
     * @return matching series and whether another accessible page exists
     * @throws IllegalArgumentException for invalid filters, paging or missing entity
     * @throws SecurityException if actor is not an administrator
     */
    NumberSeriesPage searchNumberSeries(Actor actor, long entityId, String text, int page, int size);

    /**
     * Creates a series starting at one and records the creation atomically.
     * @param actor administrator
     * @param entityId owning entity
     * @param code uppercase series code of 1–20 letters, digits or hyphens
     * @param prefix uppercase reference prefix of 1–20 letters, digits or hyphens
     * @throws SecurityException if actor is not an administrator
     * @throws IllegalArgumentException for invalid input, missing entity or duplicate code
     */
    void createNumberSeries(Actor actor, long entityId, String code, String prefix);

    /**
     * Allocates one reference atomically, or returns the prior allocation for the same key.
     * Successful allocations are serialized per series and are rolled back with the caller's
     * transaction. Keys are scoped to a series and entity; callers must retain them for retries.
     * @param actor administrator
     * @param entityId owning entity
     * @param code series code
     * @param requestKey stable key of 1–64 letters, digits, hyphens or underscores
     * @return prefix followed by the decimal sequence value
     * @throws SecurityException if actor is not an administrator
     * @throws IllegalArgumentException for invalid input, missing series or entity, or exhaustion
     */
    String allocateNumber(Actor actor, long entityId, String code, String requestKey);

    /**
     * Lists an entity's fiscal periods in date order.
     * @param actor recognized persona
     * @param entityId existing entity
     * @return periods ordered by starting date
     * @throws IllegalArgumentException if the entity does not exist
     * @throws SecurityException for an unrecognized persona or inaccessible entity
     */
    List<FiscalPeriod> fiscalPeriods(Actor actor, long entityId);

    /**
     * Lists an entity's explicitly configured fiscal years in date order.
     * Fiscal years are independent of posting periods and are never inferred from their names or the calendar.
     * @param actor recognized persona
     * @param entityId accessible entity
     * @return fiscal years ordered by starting date and identifier
     * @throws IllegalArgumentException if the entity does not exist
     * @throws SecurityException for an unrecognized persona or inaccessible entity
     */
    List<FiscalYear> fiscalYears(Actor actor, long entityId);

    /**
     * Searches entity periods by literal, case-insensitive name and status.
     * Results are ordered by start date and identifier; changes can shift pages.
     * @param actor recognized local persona
     * @param entityId accessible entity
     * @param text literal search text of at most 100 characters
     * @param status open/closed filter
     * @param page zero-based page, at most 1000
     * @param size page size from 1 to 100
     * @return matching periods and whether another accessible page exists
     * @throws IllegalArgumentException for invalid filters, paging or missing entity
     * @throws SecurityException for an unrecognized actor or inaccessible entity
     */
    FiscalPeriodPage searchFiscalPeriods(Actor actor, long entityId, String text,
                                         FiscalPeriodStatus status, int page, int size);

    /**
     * Finds the period containing a date, including its start and end dates.
     * This informational query does not authorize or lock a posting.
     * @param actor recognized persona
     * @param entityId existing entity
     * @param date date to find
     * @return the open or closed period, or empty when no period covers the date
     * @throws IllegalArgumentException if the date is null or the entity does not exist
     * @throws SecurityException for an unrecognized persona or inaccessible entity
     */
    Optional<FiscalPeriod> fiscalPeriodOn(Actor actor, long entityId, LocalDate date);

    /**
     * Finds the configured fiscal year containing a date, including its start and end dates.
     * This informational read does not lock or authorize a posting and has no calendar-year fallback.
     * @param actor recognized persona
     * @param entityId accessible entity
     * @param date date to find
     * @return the covering fiscal year, or empty when no configured range covers the date
     * @throws IllegalArgumentException if the date is null or the entity does not exist
     * @throws SecurityException for an unrecognized persona or inaccessible entity
     */
    Optional<FiscalYear> fiscalYearOn(Actor actor, long entityId, LocalDate date);

    /**
     * Locks and requires an open period covering a posting date until the caller's
     * transaction ends. The caller must already have an active transaction and
     * must perform its posting effects in that same transaction. This guard does
     * not itself post anything.
     * @param actor administrator
     * @param entityId existing entity
     * @param date posting date
     * @return the locked open period
     * @throws IllegalArgumentException if the date is invalid or no open period covers it
     * @throws SecurityException if actor is not an administrator
     * @throws org.springframework.transaction.IllegalTransactionStateException if no transaction is active
     */
    FiscalPeriod requireOpenFiscalPeriodForPosting(Actor actor, long entityId, LocalDate date);

    /**
     * Creates an open, non-overlapping inclusive fiscal period.
     * @param actor administrator
     * @param entityId owning entity
     * @param name nonblank name of at most 40 characters after trimming
     * @param startsOn inclusive start
     * @param endsOn inclusive end
     * @throws IllegalArgumentException for invalid input, overlap or duplicate name
     * @throws SecurityException if actor is not an administrator
     */
    void createFiscalPeriod(Actor actor, long entityId, String name, java.time.LocalDate startsOn, java.time.LocalDate endsOn);

    /**
     * Creates an immutable, inclusive fiscal-year range and records its creation atomically.
     * @param actor administrator
     * @param entityId owning entity
     * @param name nonblank entity-unique name of at most 40 characters after trimming
     * @param startsOn inclusive start date
     * @param endsOn inclusive end date
     * @throws IllegalArgumentException for invalid input, missing entity, duplicate name or overlapping range
     * @throws SecurityException if actor is not an administrator
     */
    void createFiscalYear(Actor actor, long entityId, String name, LocalDate startsOn, LocalDate endsOn);

    /**
     * Closes an open period, preserving it as historical configuration.
     * @param actor administrator
     * @param entityId owning entity
     * @param periodId period identifier
     * @throws IllegalArgumentException if period is missing or already closed
     * @throws SecurityException if actor is not an administrator
     */
    void closeFiscalPeriod(Actor actor, long entityId, long periodId);
}
