// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

import org.kitchensink.erp.foundation.api.Actor;
import java.util.List;

/** Operations on the local fictional organization. */
public interface PlatformService {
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
     * Synchronously snapshots entity configuration counts and audits the completed run.
     * The snapshot and audit participate in the caller's transaction.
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
     * Lists entities available to the selected local persona.
     * @param actor selected local demo persona
     * @return entities ordered by reference
     * @throws SecurityException for an unrecognized actor
     */
    List<LegalEntity> legalEntities(Actor actor);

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
     * @param recipient local persona identifier, admin or viewer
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
     * Closes an open period, preserving it as historical configuration.
     * @param actor administrator
     * @param entityId owning entity
     * @param periodId period identifier
     * @throws IllegalArgumentException if period is missing or already closed
     * @throws SecurityException if actor is not an administrator
     */
    void closeFiscalPeriod(Actor actor, long entityId, long periodId);
}
