// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.internal;

import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.AuditEntry;
import org.kitchensink.erp.platform.api.AuditPage;
import org.kitchensink.erp.platform.api.Attachment;
import org.kitchensink.erp.platform.api.AttachmentContent;
import org.kitchensink.erp.platform.api.AttachmentPage;
import org.kitchensink.erp.platform.api.AttachmentStatus;
import org.kitchensink.erp.platform.api.ConfigurationSnapshot;
import org.kitchensink.erp.platform.api.ConfigurationSnapshotComparison;
import org.kitchensink.erp.platform.api.ConfigurationSnapshotPage;
import org.kitchensink.erp.platform.api.ConfigurationReadiness;
import org.kitchensink.erp.platform.api.ConfigurationReadinessPage;
import org.kitchensink.erp.platform.api.JobExecutionFailure;
import org.kitchensink.erp.platform.api.JobExecutionFailurePage;
import org.kitchensink.erp.platform.api.PlatformJobType;
import org.kitchensink.erp.platform.api.ReadinessStatus;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.LegalEntityPage;
import org.kitchensink.erp.platform.api.Location;
import org.kitchensink.erp.platform.api.LocationPage;
import org.kitchensink.erp.platform.api.LocationStatus;
import org.kitchensink.erp.platform.api.LocalPersona;
import org.kitchensink.erp.platform.api.LocalPersonaPage;
import org.kitchensink.erp.platform.api.LocalPersonaStatus;
import org.kitchensink.erp.platform.api.Notification;
import org.kitchensink.erp.platform.api.NotificationPage;
import org.kitchensink.erp.platform.api.NotificationReadStatus;
import org.kitchensink.erp.platform.api.OrganizationUnit;
import org.kitchensink.erp.platform.api.OrganizationUnitPage;
import org.kitchensink.erp.platform.api.OrganizationUnitStatus;
import org.kitchensink.erp.platform.api.NumberSeries;
import org.kitchensink.erp.platform.api.NumberSeriesPage;
import org.kitchensink.erp.platform.api.FiscalPeriod;
import org.kitchensink.erp.platform.api.FiscalPeriodPage;
import org.kitchensink.erp.platform.api.FiscalPeriodStatus;
import org.kitchensink.erp.platform.api.FiscalYear;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.time.LocalDate;
import java.time.ZoneId;

/** JDBC implementation of the organization use cases. */
public class JdbcPlatformService implements PlatformService {
    private final JdbcTemplate jdbc;

    /**
     * Constructs the service.
     * @param jdbc transaction-aware JDBC access
     */
    public JdbcPlatformService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<LocalPersona> localPersonas() {
        return jdbc.query("SELECT id, display_name, role, active FROM local_persona ORDER BY id",
                (rs, row) -> new LocalPersona(rs.getString("id"), rs.getString("display_name"),
                        Actor.Role.valueOf(rs.getString("role")), rs.getBoolean("active")));
    }

    @Override
    public LocalPersonaPage searchLocalPersonas(Actor actor, String text, LocalPersonaStatus status, int page, int size) {
        requireAdmin(actor);
        if (text == null || text.length() > 100 || status == null) {
            throw new IllegalArgumentException("Invalid persona search filter.");
        }
        if (page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Invalid persona page or page size.");
        }
        List<LocalPersona> entries = jdbc.query(
                "SELECT id, display_name, role, active FROM local_persona "
                        + "WHERE (LOCATE(LOWER(?), LOWER(id)) > 0 OR LOCATE(LOWER(?), LOWER(display_name)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(role)) > 0) AND (? = 'ALL' OR active = ?) "
                        + "ORDER BY id LIMIT ? OFFSET ?",
                (rs, row) -> new LocalPersona(rs.getString("id"), rs.getString("display_name"),
                        Actor.Role.valueOf(rs.getString("role")), rs.getBoolean("active")),
                text, text, text, status.name(), status == LocalPersonaStatus.ACTIVE, size + 1, page * size);
        return new LocalPersonaPage(entries.size() > size ? entries.subList(0, size) : entries,
                entries.size() > size && page < 1000);
    }

    @Override
    public LocalPersonaPage searchSelectablePersonas(String text, int page, int size) {
        if (text == null || text.length() > 100) {
            throw new IllegalArgumentException("Invalid persona search filter.");
        }
        if (page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Invalid persona page or page size.");
        }
        List<LocalPersona> entries = jdbc.query(
                "SELECT id, display_name, role, active FROM local_persona "
                        + "WHERE active = TRUE AND (LOCATE(LOWER(?), LOWER(id)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(display_name)) > 0 OR LOCATE(LOWER(?), LOWER(role)) > 0) "
                        + "ORDER BY id LIMIT ? OFFSET ?",
                (rs, row) -> new LocalPersona(rs.getString("id"), rs.getString("display_name"),
                        Actor.Role.valueOf(rs.getString("role")), rs.getBoolean("active")),
                text, text, text, size + 1, page * size);
        return new LocalPersonaPage(entries.size() > size ? entries.subList(0, size) : entries,
                entries.size() > size && page < 1000);
    }

    @Override
    public LocalPersona selectablePersona(String id) {
        return jdbc.query("SELECT id, display_name, role, active FROM local_persona WHERE id = ? AND active = TRUE",
                (rs, row) -> new LocalPersona(rs.getString("id"), rs.getString("display_name"),
                        Actor.Role.valueOf(rs.getString("role")), rs.getBoolean("active")), id)
                .stream().findFirst().orElseThrow(() -> new IllegalArgumentException("Unknown persona."));
    }

    @Override
    public Actor localActor(String id) {
        return jdbc.query("SELECT id, role FROM local_persona WHERE id = ? AND active = TRUE",
                (rs, row) -> new Actor(rs.getString("id"), Actor.Role.valueOf(rs.getString("role"))), id)
                .stream().findFirst().orElseThrow(() -> new IllegalArgumentException("Unknown persona."));
    }

    @Override
    @Transactional
    public void createLocalPersona(Actor actor, String id, String displayName, Actor.Role role) {
        requireAdmin(actor);
        if (id == null || !id.matches("[a-z0-9][a-z0-9_-]{0,39}")) {
            throw new IllegalArgumentException("Persona identifier must use 1–40 lowercase letters, digits, hyphens or underscores.");
        }
        String normalized = personaName(displayName);
        if (role == null) {
            throw new IllegalArgumentException("Choose a persona role.");
        }
        try {
            jdbc.update("INSERT INTO local_persona (id, display_name, role) VALUES (?, ?, ?)",
                    id, normalized, role.name());
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Persona identifier already exists.", ex);
        }
        if (role == Actor.Role.VIEWER) {
            jdbc.update("INSERT INTO persona_entity_membership (persona_id, entity_id) VALUES (?, 1)", id);
        }
        jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                actor.id(), "Local persona created: " + id + " role " + role.name());
    }

    @Override
    @Transactional
    public void renameLocalPersona(Actor actor, String personaId, String displayName) {
        requireAdmin(actor);
        String normalized = personaName(displayName);
        List<String> names = jdbc.query("SELECT display_name FROM local_persona WHERE id = ? FOR UPDATE",
                (rs, row) -> rs.getString("display_name"), personaId);
        if (names.isEmpty()) {
            throw new IllegalArgumentException("Unknown persona.");
        }
        if (!names.getFirst().equals(normalized)) {
            jdbc.update("UPDATE local_persona SET display_name = ? WHERE id = ?", normalized, personaId);
            jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                    actor.id(), "Local persona renamed: " + personaId + " from " + names.getFirst() + " to " + normalized);
        }
    }

    private static String personaName(String displayName) {
        if (displayName == null || displayName.isBlank() || displayName.strip().length() > 80) {
            throw new IllegalArgumentException("Enter a persona name between 1 and 80 characters.");
        }
        return displayName.strip();
    }

    @Override
    @Transactional
    public void setLocalPersonaActive(Actor actor, String personaId, boolean active) {
        requireAdmin(actor);
        List<Boolean> states = jdbc.query("SELECT active FROM local_persona WHERE id = ? FOR UPDATE",
                (rs, row) -> rs.getBoolean("active"), personaId);
        if (states.isEmpty()) {
            throw new IllegalArgumentException("Unknown persona.");
        }
        if (!active && ("admin".equals(personaId) || "viewer".equals(personaId))) {
            throw new IllegalArgumentException("The original admin and viewer personas cannot be deactivated.");
        }
        if (states.getFirst() != active) {
            jdbc.update("UPDATE local_persona SET active = ? WHERE id = ?", active, personaId);
            jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                    actor.id(), "Local persona " + (active ? "activated: " : "deactivated: ") + personaId);
        }
    }

    @Override
    @Transactional
    public void setLocalPersonaRole(Actor actor, String personaId, Actor.Role role) {
        requireAdmin(actor);
        if (role == null) {
            throw new IllegalArgumentException("Choose a persona role.");
        }
        List<String> roles = jdbc.query("SELECT role FROM local_persona WHERE id = ? FOR UPDATE",
                (rs, row) -> rs.getString("role"), personaId);
        if (roles.isEmpty()) {
            throw new IllegalArgumentException("Unknown persona.");
        }
        String oldRole = roles.getFirst();
        if (!oldRole.equals(role.name())) {
            if ("admin".equals(personaId) || "viewer".equals(personaId)) {
                throw new IllegalArgumentException("The original admin and viewer roles cannot be changed.");
            }
            if (role == Actor.Role.VIEWER && !hasPersonaMembership(personaId, 1)) {
                jdbc.update("INSERT INTO persona_entity_membership (persona_id, entity_id) VALUES (?, 1)", personaId);
            }
            jdbc.update("UPDATE local_persona SET role = ? WHERE id = ?", role.name(), personaId);
            jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                    actor.id(), "Local persona role changed: " + personaId + " from " + oldRole + " to " + role.name());
        }
    }

    @Override
    public String organizationName() {
        return jdbc.queryForObject("SELECT name FROM organization WHERE id = 1", String.class);
    }

    @Override
    @Transactional
    public void rename(Actor actor, String name) {
        requireAdmin(actor);
        if (name == null || name.isBlank() || name.strip().length() > 200) {
            throw new IllegalArgumentException("Enter a name between 1 and 200 characters.");
        }
        String normalized = name.strip();
        jdbc.update("UPDATE organization SET name = ? WHERE id = 1", normalized);
        jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                actor.id(), "Organization renamed to " + normalized);
    }

    @Override
    public List<AuditEntry> audit(Actor actor) {
        requireAdmin(actor);
        return jdbc.query("SELECT id, actor_id, description, occurred_at FROM organization_audit ORDER BY id DESC",
                (rs, row) -> new AuditEntry(rs.getLong("id"), rs.getString("actor_id"),
                        rs.getString("description"), rs.getTimestamp("occurred_at").toInstant()));
    }

    @Override
    @Transactional
    public void recordAuditEvent(Actor actor, String description) {
        requireAdmin(actor);
        if (description == null || description.isBlank() || description.length() > 500) {
            throw new IllegalArgumentException("Invalid audit description.");
        }
        jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                actor.id(), description.strip());
    }

    @Override
    public AuditPage searchAudit(Actor actor, String text, int page, int size) {
        return searchAudit(actor, text, "", page, size);
    }

    @Override
    public AuditPage searchAudit(Actor actor, String text, String actorText, int page, int size) {
        requireAdmin(actor);
        if (text == null || text.length() > 100 || actorText == null || actorText.length() > 40) {
            throw new IllegalArgumentException("Invalid audit search filter.");
        }
        if (page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Invalid audit page or page size.");
        }
        List<AuditEntry> entries = jdbc.query(
                "SELECT id, actor_id, description, occurred_at FROM organization_audit "
                        + "WHERE LOCATE(LOWER(?), LOWER(description)) > 0 "
                        + "AND LOCATE(LOWER(?), LOWER(actor_id)) > 0 ORDER BY id DESC LIMIT ? OFFSET ?",
                (rs, row) -> new AuditEntry(rs.getLong("id"), rs.getString("actor_id"),
                        rs.getString("description"), rs.getTimestamp("occurred_at").toInstant()),
                text, actorText, size + 1, page * size);
        boolean hasNext = entries.size() > size && page < 1000;
        return new AuditPage(entries.size() > size ? entries.subList(0, size) : entries, hasNext);
    }

    @Override
    @Transactional
    public void runConfigurationSnapshot(Actor actor, long entityId) {
        requireAdmin(actor);
        legalEntity(actor, entityId);
        jdbc.update("INSERT INTO configuration_snapshot_job "
                        + "(entity_id, actor_id, completed_at, open_periods, active_locations, inactive_locations, active_units, inactive_units) "
                        + "SELECT ?, ?, CURRENT_TIMESTAMP, "
                        + "(SELECT COUNT(*) FROM fiscal_period WHERE entity_id = ? AND status = 'OPEN'), "
                        + "(SELECT COUNT(*) FROM platform_location WHERE entity_id = ? AND active = TRUE), "
                        + "(SELECT COUNT(*) FROM platform_location WHERE entity_id = ? AND active = FALSE), "
                        + "(SELECT COUNT(*) FROM organization_unit WHERE entity_id = ? AND active = TRUE), "
                        + "(SELECT COUNT(*) FROM organization_unit WHERE entity_id = ? AND active = FALSE)",
                entityId, actor.id(), entityId, entityId, entityId, entityId, entityId);
        jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                actor.id(), "Configuration snapshot completed for entity " + entityId);
    }

    @Override
    public ConfigurationSnapshotPage configurationSnapshots(Actor actor, long entityId, int page, int size) {
        requireAdmin(actor);
        legalEntity(actor, entityId);
        if (page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Invalid job history page or page size.");
        }
        List<ConfigurationSnapshot> entries = jdbc.query(
                "SELECT id, actor_id, completed_at, open_periods, active_locations, inactive_locations, active_units, inactive_units "
                        + "FROM configuration_snapshot_job WHERE entity_id = ? ORDER BY id DESC LIMIT ? OFFSET ?",
                (rs, row) -> new ConfigurationSnapshot(rs.getLong("id"), rs.getString("actor_id"),
                        rs.getTimestamp("completed_at").toInstant(), rs.getLong("open_periods"),
                        rs.getLong("active_locations"), rs.getLong("inactive_locations"),
                        rs.getLong("active_units"), rs.getLong("inactive_units")), entityId, size + 1, page * size);
        return new ConfigurationSnapshotPage(entries.size() > size ? entries.subList(0, size) : entries,
                entries.size() > size && page < 1000);
    }

    @Override
    @Transactional(readOnly = true)
    public ConfigurationSnapshotComparison compareConfigurationSnapshots(Actor actor, long entityId,
                                                                          long olderSnapshotId,
                                                                          long newerSnapshotId) {
        requireAdmin(actor);
        legalEntity(actor, entityId);
        if (olderSnapshotId < 1 || newerSnapshotId < 1) {
            throw new IllegalArgumentException("Configuration snapshot IDs must be positive.");
        }
        List<ConfigurationSnapshot> snapshots = jdbc.query(
                "SELECT id, actor_id, completed_at, open_periods, active_locations, inactive_locations, "
                        + "active_units, inactive_units FROM configuration_snapshot_job "
                        + "WHERE entity_id = ? AND id IN (?, ?) ORDER BY id",
                (rs, row) -> new ConfigurationSnapshot(rs.getLong("id"), rs.getString("actor_id"),
                        rs.getTimestamp("completed_at").toInstant(), rs.getLong("open_periods"),
                        rs.getLong("active_locations"), rs.getLong("inactive_locations"),
                        rs.getLong("active_units"), rs.getLong("inactive_units")),
                entityId, olderSnapshotId, newerSnapshotId);
        ConfigurationSnapshot olderSnapshot = snapshots.stream()
                .filter(snapshot -> snapshot.id() == olderSnapshotId)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Configuration snapshot not found in this entity."));
        ConfigurationSnapshot newerSnapshot = snapshots.stream()
                .filter(snapshot -> snapshot.id() == newerSnapshotId)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Configuration snapshot not found in this entity."));
        return new ConfigurationSnapshotComparison(olderSnapshot, newerSnapshot,
                newerSnapshot.openPeriods() - olderSnapshot.openPeriods(),
                newerSnapshot.activeLocations() - olderSnapshot.activeLocations(),
                newerSnapshot.inactiveLocations() - olderSnapshot.inactiveLocations(),
                newerSnapshot.activeUnits() - olderSnapshot.activeUnits(),
                newerSnapshot.inactiveUnits() - olderSnapshot.inactiveUnits());
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordJobExecutionFailure(Actor actor, long entityId, PlatformJobType jobType, UUID reference) {
        requireAdmin(actor);
        legalEntity(actor, entityId);
        if (jobType == null || reference == null) {
            throw new IllegalArgumentException("Choose a job type and diagnostic reference.");
        }
        jdbc.update("INSERT INTO job_execution_failure (entity_id, actor_id, job_type, failed_at, failure_reference) "
                + "VALUES (?, ?, ?, CURRENT_TIMESTAMP, ?)", entityId, actor.id(), jobType.name(), reference.toString());
        jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                actor.id(), "Job execution failed: " + jobType.name() + " for entity " + entityId
                        + " reference " + reference);
    }

    @Override
    public JobExecutionFailurePage jobExecutionFailures(Actor actor, long entityId, int page, int size) {
        return jobExecutionFailures(actor, entityId, null, page, size);
    }

    @Override
    public JobExecutionFailurePage jobExecutionFailures(Actor actor, long entityId, PlatformJobType jobType, int page, int size) {
        return searchJobExecutionFailures(actor, entityId, "", jobType, page, size);
    }

    @Override
    public JobExecutionFailurePage searchJobExecutionFailures(Actor actor, long entityId, String referenceText,
                                                               PlatformJobType jobType, int page, int size) {
        requireAdmin(actor);
        legalEntity(actor, entityId);
        if (referenceText == null || referenceText.length() > 36) {
            throw new IllegalArgumentException("Invalid job failure reference filter.");
        }
        if (page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Invalid job history page or page size.");
        }
        List<JobExecutionFailure> entries = jdbc.query(
                "SELECT id, actor_id, job_type, failed_at, failure_reference FROM job_execution_failure "
                        + "WHERE entity_id = ? AND LOCATE(LOWER(?), LOWER(COALESCE(failure_reference, ''))) > 0 "
                        + "AND (? = 'ALL' OR job_type = ?) ORDER BY id DESC LIMIT ? OFFSET ?",
                (rs, row) -> new JobExecutionFailure(rs.getLong("id"), rs.getString("actor_id"),
                        PlatformJobType.valueOf(rs.getString("job_type")),
                        rs.getTimestamp("failed_at").toInstant(), rs.getString("failure_reference") == null
                                ? null : UUID.fromString(rs.getString("failure_reference"))),
                entityId, referenceText, jobType == null ? "ALL" : jobType.name(), jobType == null ? "ALL" : jobType.name(),
                size + 1, page * size);
        return new JobExecutionFailurePage(entries.size() > size ? entries.subList(0, size) : entries,
                entries.size() > size && page < 1000);
    }

    @Override
    @Transactional
    public boolean runConfigurationReadiness(Actor actor, long entityId) {
        requireAdmin(actor);
        legalEntity(actor, entityId);
        var counts = jdbc.queryForObject(
                "SELECT (SELECT COUNT(*) FROM fiscal_period WHERE entity_id = ? AND status = 'OPEN') AS periods, "
                        + "(SELECT COUNT(*) FROM platform_location WHERE entity_id = ? AND active = TRUE) AS locations",
                (rs, row) -> new long[]{rs.getLong("periods"), rs.getLong("locations")}, entityId, entityId);
        boolean passed = counts[0] > 0 && counts[1] > 0;
        String result = passed ? "PASSED" : "FAILED";
        jdbc.update("INSERT INTO configuration_readiness_job "
                        + "(entity_id, actor_id, completed_at, open_periods, active_locations, status) "
                        + "VALUES (?, ?, CURRENT_TIMESTAMP, ?, ?, ?)",
                entityId, actor.id(), counts[0], counts[1], result);
        jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                actor.id(), "Configuration readiness " + result + " for entity " + entityId);
        return passed;
    }

    @Override
    public ConfigurationReadinessPage configurationReadinessHistory(Actor actor, long entityId, int page, int size) {
        return configurationReadinessHistory(actor, entityId, ReadinessStatus.ALL, page, size);
    }

    @Override
    public ConfigurationReadinessPage configurationReadinessHistory(Actor actor, long entityId, ReadinessStatus status, int page, int size) {
        requireAdmin(actor);
        legalEntity(actor, entityId);
        if (status == null) {
            throw new IllegalArgumentException("Invalid readiness status filter.");
        }
        if (page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Invalid job history page or page size.");
        }
        List<ConfigurationReadiness> entries = jdbc.query(
                "SELECT id, actor_id, completed_at, open_periods, active_locations, status "
                        + "FROM configuration_readiness_job WHERE entity_id = ? "
                        + "AND (? = 'ALL' OR status = ?) ORDER BY id DESC LIMIT ? OFFSET ?",
                (rs, row) -> new ConfigurationReadiness(rs.getLong("id"), rs.getString("actor_id"),
                        rs.getTimestamp("completed_at").toInstant(), rs.getLong("open_periods"),
                        rs.getLong("active_locations"), "PASSED".equals(rs.getString("status"))),
                entityId, status.name(), status.name(), size + 1, page * size);
        return new ConfigurationReadinessPage(entries.size() > size ? entries.subList(0, size) : entries,
                entries.size() > size && page < 1000);
    }

    @Override
    @Transactional
    public void addAttachment(Actor actor, long entityId, String filename, byte[] content) {
        requireAdmin(actor);
        legalEntity(actor, entityId);
        if (filename == null || !filename.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,119}") || filename.contains("..")) {
            throw new IllegalArgumentException("Filename must use letters, digits, dots, underscores or hyphens without paths.");
        }
        if (content == null || content.length == 0 || content.length > 1048576) {
            throw new IllegalArgumentException("Attachment must contain 1 to 1048576 bytes.");
        }
        jdbc.update("INSERT INTO local_attachment (entity_id, filename, content, byte_count, actor_id, created_at) "
                + "VALUES (?, ?, ?, ?, ?, CURRENT_TIMESTAMP)", entityId, filename, content, content.length, actor.id());
        jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                actor.id(), "Attachment uploaded: " + filename + " for entity " + entityId);
    }

    @Override
    public AttachmentPage attachments(Actor actor, long entityId, int page, int size) {
        return searchAttachments(actor, entityId, "", page, size);
    }

    @Override
    public AttachmentPage searchAttachments(Actor actor, long entityId, String text, int page, int size) {
        return searchAttachments(actor, entityId, text, AttachmentStatus.ALL, page, size);
    }

    @Override
    public AttachmentPage searchAttachments(Actor actor, long entityId, String text, AttachmentStatus status, int page, int size) {
        legalEntity(actor, entityId);
        if (text == null || text.length() > 100 || status == null) {
            throw new IllegalArgumentException("Invalid attachment search filter.");
        }
        if (page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Invalid attachment page or page size.");
        }
        List<Attachment> entries = jdbc.query("SELECT id, filename, byte_count, actor_id, created_at, archived, location_id FROM local_attachment "
                        + "WHERE entity_id = ? AND LOCATE(LOWER(?), LOWER(filename)) > 0 "
                        + "AND (? = 'ALL' OR archived = ?) ORDER BY id DESC LIMIT ? OFFSET ?",
                (rs, row) -> new Attachment(rs.getLong("id"), rs.getString("filename"), rs.getInt("byte_count"),
                        rs.getString("actor_id"), rs.getTimestamp("created_at").toInstant(), rs.getBoolean("archived"),
                        rs.getObject("location_id", Long.class)),
                entityId, text, status.name(), status == AttachmentStatus.ARCHIVED, size + 1, page * size);
        return new AttachmentPage(entries.size() > size ? entries.subList(0, size) : entries,
                entries.size() > size && page < 1000);
    }

    @Override
    public AttachmentContent attachment(Actor actor, long entityId, long attachmentId) {
        legalEntity(actor, entityId);
        return jdbc.query("SELECT filename, content FROM local_attachment WHERE entity_id = ? AND id = ? AND archived = FALSE",
                (rs, row) -> new AttachmentContent(rs.getString("filename"), rs.getBytes("content")),
                entityId, attachmentId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Attachment not found in this entity."));
    }

    @Override
    @Transactional
    public void setAttachmentArchived(Actor actor, long entityId, long attachmentId, boolean archived) {
        requireAdmin(actor);
        legalEntity(actor, entityId);
        List<Attachment> entries = jdbc.query("SELECT id, filename, byte_count, actor_id, created_at, archived, location_id "
                        + "FROM local_attachment WHERE entity_id = ? AND id = ? FOR UPDATE",
                (rs, row) -> new Attachment(rs.getLong("id"), rs.getString("filename"), rs.getInt("byte_count"),
                        rs.getString("actor_id"), rs.getTimestamp("created_at").toInstant(), rs.getBoolean("archived"),
                        rs.getObject("location_id", Long.class)),
                entityId, attachmentId);
        if (entries.isEmpty()) {
            throw new IllegalArgumentException("Attachment not found in this entity.");
        }
        Attachment attachment = entries.getFirst();
        if (attachment.archived() != archived) {
            jdbc.update("UPDATE local_attachment SET archived = ? WHERE entity_id = ? AND id = ?",
                    archived, entityId, attachmentId);
            jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                    actor.id(), "Attachment " + (archived ? "archived: " : "restored: ")
                            + attachment.filename() + " for entity " + entityId);
        }
    }

    @Override
    @Transactional
    public void assignAttachmentLocation(Actor actor, long entityId, long attachmentId, Long locationId) {
        requireAdmin(actor);
        legalEntity(actor, entityId);
        List<Attachment> entries = jdbc.query("SELECT id, filename, byte_count, actor_id, created_at, archived, location_id "
                        + "FROM local_attachment WHERE entity_id = ? AND id = ? FOR UPDATE",
                (rs, row) -> new Attachment(rs.getLong("id"), rs.getString("filename"), rs.getInt("byte_count"),
                        rs.getString("actor_id"), rs.getTimestamp("created_at").toInstant(), rs.getBoolean("archived"),
                        rs.getObject("location_id", Long.class)), entityId, attachmentId);
        if (entries.isEmpty()) {
            throw new IllegalArgumentException("Attachment not found in this entity.");
        }
        if (locationId != null) {
            requireLocation(entityId, locationId);
        }
        Attachment attachment = entries.getFirst();
        if (!Objects.equals(attachment.locationId(), locationId)) {
            jdbc.update("UPDATE local_attachment SET location_id = ? WHERE entity_id = ? AND id = ?",
                    locationId, entityId, attachmentId);
            jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                    actor.id(), "Attachment location changed: " + attachment.id() + " for entity " + entityId
                            + " from " + (attachment.locationId() == null ? "unassigned" : attachment.locationId())
                            + " to " + (locationId == null ? "unassigned" : locationId));
        }
    }

    @Override
    public AttachmentPage locationAttachments(Actor actor, long entityId, long locationId, int page, int size) {
        return locationAttachments(actor, entityId, locationId, AttachmentStatus.ALL, page, size);
    }

    @Override
    public AttachmentPage locationAttachments(Actor actor, long entityId, long locationId, AttachmentStatus status, int page, int size) {
        return searchLocationAttachments(actor, entityId, locationId, "", status, page, size);
    }

    @Override
    public AttachmentPage searchLocationAttachments(Actor actor, long entityId, long locationId, String text,
                                                    AttachmentStatus status, int page, int size) {
        legalEntity(actor, entityId);
        requireLocation(entityId, locationId);
        if (status == null || text == null || text.length() > 100) {
            throw new IllegalArgumentException("Invalid attachment search filter.");
        }
        if (page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Invalid attachment page or page size.");
        }
        List<Attachment> entries = jdbc.query("SELECT id, filename, byte_count, actor_id, created_at, archived, location_id "
                        + "FROM local_attachment WHERE entity_id = ? AND location_id = ? "
                        + "AND LOCATE(LOWER(?), LOWER(filename)) > 0 "
                        + "AND (? = 'ALL' OR archived = ?) ORDER BY id DESC LIMIT ? OFFSET ?",
                (rs, row) -> new Attachment(rs.getLong("id"), rs.getString("filename"), rs.getInt("byte_count"),
                        rs.getString("actor_id"), rs.getTimestamp("created_at").toInstant(), rs.getBoolean("archived"),
                        rs.getObject("location_id", Long.class)), entityId, locationId, text, status.name(),
                status == AttachmentStatus.ARCHIVED, size + 1, page * size);
        return new AttachmentPage(entries.size() > size ? entries.subList(0, size) : entries,
                entries.size() > size && page < 1000);
    }

    private void requireLocation(long entityId, long locationId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM platform_location WHERE entity_id = ? AND id = ?",
                Integer.class, entityId, locationId);
        if (count == null || count == 0) {
            throw new IllegalArgumentException("Location not found in this entity.");
        }
    }

    @Override
    public List<LegalEntity> legalEntities(Actor actor) {
        requirePersona(actor);
        return jdbc.query("SELECT id, code, name, currency FROM legal_entity "
                        + "WHERE ? = 'ADMIN' OR EXISTS (SELECT 1 FROM persona_entity_membership m "
                        + "WHERE m.entity_id = legal_entity.id AND m.persona_id = ?) "
                        + "ORDER BY code",
                (rs, row) -> new LegalEntity(rs.getLong("id"), rs.getString("code"),
                        rs.getString("name"), rs.getString("currency")), actor.role().name(), actor.id());
    }

    @Override
    public LegalEntityPage searchLegalEntities(Actor actor, String text, int page, int size) {
        requirePersona(actor);
        if (text == null || text.length() > 100) {
            throw new IllegalArgumentException("Invalid legal entity search filter.");
        }
        if (page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Invalid legal entity page or page size.");
        }
        List<LegalEntity> entries = jdbc.query(
                "SELECT id, code, name, currency FROM legal_entity "
                        + "WHERE (? = 'ADMIN' OR EXISTS (SELECT 1 FROM persona_entity_membership m "
                        + "WHERE m.entity_id = legal_entity.id AND m.persona_id = ?)) "
                        + "AND (LOCATE(LOWER(?), LOWER(code)) > 0 OR LOCATE(LOWER(?), LOWER(name)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(currency)) > 0) ORDER BY code LIMIT ? OFFSET ?",
                (rs, row) -> new LegalEntity(rs.getLong("id"), rs.getString("code"),
                        rs.getString("name"), rs.getString("currency")),
                actor.role().name(), actor.id(), text, text, text, size + 1, page * size);
        return new LegalEntityPage(entries.size() > size ? entries.subList(0, size) : entries,
                entries.size() > size && page < 1000);
    }

    @Override
    public LegalEntity legalEntity(Actor actor, long id) {
        requirePersona(actor);
        LegalEntity entity = jdbc.query("SELECT id, code, name, currency FROM legal_entity WHERE id = ?",
                (rs, row) -> new LegalEntity(rs.getLong("id"), rs.getString("code"),
                        rs.getString("name"), rs.getString("currency")), id).stream()
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Legal entity not found."));
        if (actor.role() == Actor.Role.VIEWER && !hasPersonaMembership(actor.id(), id)) {
            throw new SecurityException("Entity access denied.");
        }
        return entity;
    }

    @Override
    @Transactional
    public void createLegalEntity(Actor actor, String code, String name, String currency) {
        requireAdmin(actor);
        if (code == null || !code.matches("[A-Z0-9-]{1,20}")) {
            throw new IllegalArgumentException("Reference must contain 1–20 uppercase letters, digits or hyphens.");
        }
        String normalized = legalEntityName(name);
        if (currency == null || !List.of("EUR", "GBP", "USD").contains(currency)) {
            throw new IllegalArgumentException("Choose EUR, GBP or USD.");
        }
        try {
            jdbc.update("INSERT INTO legal_entity (code, name, currency) VALUES (?, ?, ?)", code, normalized, currency);
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Legal entity reference already exists.", ex);
        }
        jdbc.update("INSERT INTO persona_entity_membership (persona_id, entity_id) SELECT 'viewer', id FROM legal_entity WHERE code = ?", code);
        jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                actor.id(), "Legal entity created: " + code);
    }

    @Override
    @Transactional
    public void renameLegalEntity(Actor actor, long entityId, String name) {
        requireAdmin(actor);
        String normalized = legalEntityName(name);
        List<String> names = jdbc.query("SELECT name FROM legal_entity WHERE id = ? FOR UPDATE",
                (rs, row) -> rs.getString("name"), entityId);
        if (names.isEmpty()) {
            throw new IllegalArgumentException("Legal entity not found.");
        }
        if (!names.getFirst().equals(normalized)) {
            jdbc.update("UPDATE legal_entity SET name = ? WHERE id = ?", normalized, entityId);
            jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                    actor.id(), "Legal entity renamed: " + entityId + " from " + names.getFirst() + " to " + normalized);
        }
    }

    private static String legalEntityName(String name) {
        if (name == null || name.isBlank() || name.strip().length() > 120) {
            throw new IllegalArgumentException("Enter a name between 1 and 120 characters.");
        }
        return name.strip();
    }

    @Override
    public String entityTimeZone(Actor actor, long entityId) {
        legalEntity(actor, entityId);
        return jdbc.query("SELECT time_zone FROM legal_entity WHERE id = ?",
                (rs, row) -> rs.getString("time_zone"), entityId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Legal entity not found."));
    }

    @Override
    @Transactional
    public void setEntityTimeZone(Actor actor, long entityId, String timeZone) {
        requireAdmin(actor);
        if (timeZone == null || timeZone.length() > 100
                || !("UTC".equals(timeZone) || ZoneId.getAvailableZoneIds().contains(timeZone))) {
            throw new IllegalArgumentException("Enter UTC or a valid IANA time zone.");
        }
        List<String> zones = jdbc.query("SELECT time_zone FROM legal_entity WHERE id = ? FOR UPDATE",
                (rs, row) -> rs.getString("time_zone"), entityId);
        if (zones.isEmpty()) {
            throw new IllegalArgumentException("Legal entity not found.");
        }
        if (!zones.getFirst().equals(timeZone)) {
            jdbc.update("UPDATE legal_entity SET time_zone = ? WHERE id = ?", timeZone, entityId);
            jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                    actor.id(), "Entity time zone changed: " + entityId + " from " + zones.getFirst() + " to " + timeZone);
        }
    }

    @Override
    public int entityPageSize(Actor actor, long entityId) {
        legalEntity(actor, entityId);
        return jdbc.queryForObject("SELECT page_size FROM legal_entity WHERE id = ?", Integer.class, entityId);
    }

    @Override
    @Transactional
    public void setEntityPageSize(Actor actor, long entityId, int pageSize) {
        requireAdmin(actor);
        if (!List.of(5, 10, 20, 50).contains(pageSize)) {
            throw new IllegalArgumentException("Choose a page size of 5, 10, 20 or 50.");
        }
        List<Integer> sizes = jdbc.query("SELECT page_size FROM legal_entity WHERE id = ? FOR UPDATE",
                (rs, row) -> rs.getInt("page_size"), entityId);
        if (sizes.isEmpty()) {
            throw new IllegalArgumentException("Legal entity not found.");
        }
        if (sizes.getFirst() != pageSize) {
            jdbc.update("UPDATE legal_entity SET page_size = ? WHERE id = ?", pageSize, entityId);
            jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                    actor.id(), "Entity page size changed: " + entityId + " from " + sizes.getFirst() + " to " + pageSize);
        }
    }

    @Override
    public boolean viewerHasEntityAccess(Actor actor, long entityId) {
        return personaHasEntityAccess(actor, entityId, "viewer");
    }

    @Override
    @Transactional
    public void setViewerEntityAccess(Actor actor, long entityId, boolean allowed) {
        setPersonaEntityAccess(actor, entityId, "viewer", allowed);
    }

    @Override
    public boolean personaHasEntityAccess(Actor actor, long entityId, String personaId) {
        requireAdmin(actor);
        legalEntity(actor, entityId);
        requireViewer(personaId, false);
        return hasPersonaMembership(personaId, entityId);
    }

    @Override
    @Transactional
    public void setPersonaEntityAccess(Actor actor, long entityId, String personaId, boolean allowed) {
        requireAdmin(actor);
        requireViewer(personaId, true);
        List<Long> locked = jdbc.query("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE",
                (rs, row) -> rs.getLong(1), entityId);
        if (locked.isEmpty()) {
            throw new IllegalArgumentException("Legal entity not found.");
        }
        if (entityId == 1 && !allowed) {
            throw new IllegalArgumentException("Viewer access to the default entity cannot be revoked.");
        }
        if (hasPersonaMembership(personaId, entityId) != allowed) {
            if (allowed) {
                jdbc.update("INSERT INTO persona_entity_membership (persona_id, entity_id) VALUES (?, ?)", personaId, entityId);
            } else {
                jdbc.update("DELETE FROM persona_entity_membership WHERE persona_id = ? AND entity_id = ?", personaId, entityId);
            }
            jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                    actor.id(), "Viewer entity access " + (allowed ? "granted" : "revoked") + ": " + entityId
                            + ("viewer".equals(personaId) ? "" : " persona " + personaId));
        }
    }

    private void requireViewer(String personaId, boolean lock) {
        List<String> roles = jdbc.query("SELECT role FROM local_persona WHERE id = ?" + (lock ? " FOR UPDATE" : ""),
                (rs, row) -> rs.getString("role"), personaId);
        if (roles.isEmpty()) {
            throw new IllegalArgumentException("Unknown persona.");
        }
        if (!"VIEWER".equals(roles.getFirst())) {
            throw new IllegalArgumentException("Choose a viewer persona.");
        }
    }

    private boolean hasPersonaMembership(String personaId, long entityId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM persona_entity_membership WHERE persona_id = ? AND entity_id = ?",
                Integer.class, personaId, entityId);
        return count != null && count > 0;
    }

    @Override
    @Transactional
    public long createPlatformSample(Actor actor) {
        requireAdmin(actor);
        jdbc.queryForObject("SELECT id FROM organization WHERE id = 1 FOR UPDATE", Long.class);
        List<Long> existing = jdbc.query("SELECT entity_id FROM platform_sample_marker WHERE id = 1",
                (rs, row) -> rs.getLong("entity_id"));
        if (!existing.isEmpty()) {
            return existing.getFirst();
        }
        createLegalEntity(actor, "KS-DEMO", "KitchenSink Sample Ltd.", "EUR");
        long entity = jdbc.queryForObject("SELECT id FROM legal_entity WHERE code = ?", Long.class, "KS-DEMO");
        createOrganizationUnit(actor, entity, "OPS", "Operations", null);
        long operations = organizationUnits(actor, entity).getFirst().id();
        createOrganizationUnit(actor, entity, "WAREHOUSE", "Warehouse", operations);
        long warehouse = organizationUnits(actor, entity).stream().filter(unit -> unit.code().equals("WAREHOUSE"))
                .findFirst().orElseThrow().id();
        createLocation(actor, entity, "DEPOT", "Sample depot");
        createLocation(actor, entity, "SERVICE", "Sample service center");
        long depot = locations(actor, entity).stream().filter(location -> location.code().equals("DEPOT"))
                .findFirst().orElseThrow().id();
        long service = locations(actor, entity).stream().filter(location -> location.code().equals("SERVICE"))
                .findFirst().orElseThrow().id();
        assignLocationUnit(actor, entity, depot, warehouse);
        setLocationActive(actor, entity, service, false);
        createFiscalPeriod(actor, entity, "FY29", LocalDate.of(2029, 1, 1), LocalDate.of(2029, 12, 31));
        long closed = fiscalPeriods(actor, entity).getFirst().id();
        closeFiscalPeriod(actor, entity, closed);
        createFiscalPeriod(actor, entity, "FY30", LocalDate.of(2030, 1, 1), LocalDate.of(2030, 12, 31));
        createNumberSeries(actor, entity, "DEMO-SALES", "DEMO-");
        sendNotification(actor, entity, "viewer", "Sample platform configuration is ready to explore.");
        jdbc.update("INSERT INTO platform_sample_marker (id, entity_id) VALUES (1, ?)", entity);
        jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                actor.id(), "Platform sample created for entity " + entity);
        return entity;
    }

    @Override
    public List<OrganizationUnit> organizationUnits(Actor actor, long entityId) {
        legalEntity(actor, entityId);
        return jdbc.query("SELECT id, code, name, parent_id, active FROM organization_unit WHERE entity_id = ? ORDER BY code",
                (rs, row) -> new OrganizationUnit(rs.getLong("id"), rs.getString("code"),
                        rs.getString("name"), rs.getObject("parent_id", Long.class), rs.getBoolean("active")), entityId);
    }

    @Override
    public OrganizationUnitPage searchOrganizationUnits(Actor actor, long entityId, String text,
                                                         OrganizationUnitStatus status, int page, int size) {
        legalEntity(actor, entityId);
        if (text == null || text.length() > 100 || status == null) {
            throw new IllegalArgumentException("Invalid organization unit search filter.");
        }
        if (page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Invalid organization unit page or page size.");
        }
        List<OrganizationUnit> entries = jdbc.query(
                "SELECT id, code, name, parent_id, active FROM organization_unit "
                        + "WHERE entity_id = ? AND (LOCATE(LOWER(?), LOWER(code)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(name)) > 0) AND (? = 'ALL' OR active = ?) "
                        + "ORDER BY code LIMIT ? OFFSET ?",
                (rs, row) -> new OrganizationUnit(rs.getLong("id"), rs.getString("code"),
                        rs.getString("name"), rs.getObject("parent_id", Long.class), rs.getBoolean("active")),
                entityId, text, text, status.name(), status == OrganizationUnitStatus.ACTIVE, size + 1, page * size);
        return new OrganizationUnitPage(entries.size() > size ? entries.subList(0, size) : entries,
                entries.size() > size && page < 1000);
    }

    @Override
    @Transactional
    public void createOrganizationUnit(Actor actor, long entityId, String code, String name, Long parentId) {
        requireAdmin(actor);
        if (code == null || !code.matches("[A-Z0-9-]{1,20}")) {
            throw new IllegalArgumentException("Unit reference must contain 1–20 uppercase letters, digits or hyphens.");
        }
        if (name == null || name.isBlank() || name.strip().length() > 120) {
            throw new IllegalArgumentException("Enter a unit name between 1 and 120 characters.");
        }
        lockHierarchy(entityId);
        List<OrganizationUnit> units = organizationUnits(actor, entityId);
        if (parentId != null && units.stream().noneMatch(unit -> unit.id() == parentId)) {
            throw new IllegalArgumentException("Parent unit not found in this entity.");
        }
        try {
            jdbc.update("INSERT INTO organization_unit (entity_id, code, name, parent_id) VALUES (?, ?, ?, ?)",
                    entityId, code, name.strip(), parentId);
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Unit reference already exists in this entity.", ex);
        }
        jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                actor.id(), "Organization unit created: " + code + " for entity " + entityId
                        + " parent " + (parentId == null ? "root" : parentId));
    }

    @Override
    @Transactional
    public void moveOrganizationUnit(Actor actor, long entityId, long unitId, Long parentId) {
        requireAdmin(actor);
        lockHierarchy(entityId);
        List<OrganizationUnit> units = organizationUnits(actor, entityId);
        OrganizationUnit unit = units.stream().filter(item -> item.id() == unitId).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unit not found in this entity."));
        Long ancestor = parentId;
        while (ancestor != null) {
            if (ancestor == unitId) {
                throw new IllegalArgumentException("A unit cannot be its own ancestor.");
            }
            Long current = ancestor;
            ancestor = units.stream().filter(item -> item.id() == current).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Parent unit not found in this entity."))
                    .parentId();
        }
        if (!Objects.equals(unit.parentId(), parentId)) {
            jdbc.update("UPDATE organization_unit SET parent_id = ? WHERE entity_id = ? AND id = ?",
                    parentId, entityId, unitId);
            jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                    actor.id(), "Organization unit moved: " + unit.code() + " for entity " + entityId
                            + " from " + (unit.parentId() == null ? "root" : unit.parentId())
                            + " to " + (parentId == null ? "root" : parentId));
        }
    }

    @Override
    @Transactional
    public void renameOrganizationUnit(Actor actor, long entityId, long unitId, String name) {
        requireAdmin(actor);
        if (name == null || name.isBlank() || name.strip().length() > 120) {
            throw new IllegalArgumentException("Enter a unit name between 1 and 120 characters.");
        }
        lockHierarchy(entityId);
        OrganizationUnit unit = organizationUnits(actor, entityId).stream().filter(item -> item.id() == unitId)
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Unit not found in this entity."));
        String normalized = name.strip();
        if (!unit.name().equals(normalized)) {
            jdbc.update("UPDATE organization_unit SET name = ? WHERE entity_id = ? AND id = ?",
                    normalized, entityId, unitId);
            jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                    actor.id(), "Organization unit renamed: " + unit.code() + " for entity " + entityId
                            + " from " + unit.name() + " to " + normalized);
        }
    }

    @Override
    @Transactional
    public void setOrganizationUnitActive(Actor actor, long entityId, long unitId, boolean active) {
        requireAdmin(actor);
        lockHierarchy(entityId);
        OrganizationUnit unit = organizationUnits(actor, entityId).stream().filter(item -> item.id() == unitId)
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Unit not found in this entity."));
        if (unit.active() != active) {
            jdbc.update("UPDATE organization_unit SET active = ? WHERE entity_id = ? AND id = ?", active, entityId, unitId);
            jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                    actor.id(), "Organization unit " + (active ? "activated: " : "deactivated: ")
                            + unit.code() + " for entity " + entityId);
        }
    }

    private void lockHierarchy(long entityId) {
        List<Long> locked = jdbc.query("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE",
                (rs, row) -> rs.getLong(1), entityId);
        if (locked.isEmpty()) {
            throw new IllegalArgumentException("Legal entity not found.");
        }
    }

    @Override
    public List<Location> locations(Actor actor, long entityId) {
        legalEntity(actor, entityId);
        return jdbc.query("SELECT id, code, name, active, unit_id, address FROM platform_location WHERE entity_id = ? ORDER BY code",
                (rs, row) -> new Location(rs.getLong("id"), rs.getString("code"), rs.getString("name"),
                        rs.getBoolean("active"), rs.getObject("unit_id", Long.class), rs.getString("address")), entityId);
    }

    @Override
    public LocationPage searchLocations(Actor actor, long entityId, String text, LocationStatus status, int page, int size) {
        legalEntity(actor, entityId);
        if (text == null || text.length() > 100 || status == null) {
            throw new IllegalArgumentException("Invalid location search filter.");
        }
        if (page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Invalid location page or page size.");
        }
        List<Location> entries = jdbc.query(
                "SELECT id, code, name, active, unit_id, address FROM platform_location "
                        + "WHERE entity_id = ? AND (LOCATE(LOWER(?), LOWER(code)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(name)) > 0 OR LOCATE(LOWER(?), LOWER(address)) > 0) "
                        + "AND (? = 'ALL' OR active = ?) ORDER BY code LIMIT ? OFFSET ?",
                (rs, row) -> new Location(rs.getLong("id"), rs.getString("code"), rs.getString("name"),
                        rs.getBoolean("active"), rs.getObject("unit_id", Long.class), rs.getString("address")),
                entityId, text, text, text, status.name(), status == LocationStatus.ACTIVE, size + 1, page * size);
        return new LocationPage(entries.size() > size ? entries.subList(0, size) : entries,
                entries.size() > size && page < 1000);
    }

    @Override
    @Transactional
    public void createLocation(Actor actor, long entityId, String code, String name) {
        requireAdmin(actor);
        legalEntity(actor, entityId);
        if (code == null || !code.matches("[A-Z0-9-]{1,20}")) {
            throw new IllegalArgumentException("Location reference must contain 1–20 uppercase letters, digits or hyphens.");
        }
        String normalized = locationName(name);
        try {
            jdbc.update("INSERT INTO platform_location (entity_id, code, name) VALUES (?, ?, ?)",
                    entityId, code, normalized);
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Location reference already exists in this entity.", ex);
        }
        jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                actor.id(), "Location created: " + code + " for entity " + entityId);
    }

    @Override
    @Transactional
    public void renameLocation(Actor actor, long entityId, long locationId, String name) {
        requireAdmin(actor);
        String normalized = locationName(name);
        Location location = lockLocation(actor, entityId, locationId);
        if (!location.name().equals(normalized)) {
            jdbc.update("UPDATE platform_location SET name = ? WHERE id = ? AND entity_id = ?",
                    normalized, locationId, entityId);
            jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                    actor.id(), "Location renamed: " + location.code() + " for entity " + entityId
                            + " from " + location.name() + " to " + normalized);
        }
    }

    @Override
    @Transactional
    public void setLocationActive(Actor actor, long entityId, long locationId, boolean active) {
        requireAdmin(actor);
        Location location = lockLocation(actor, entityId, locationId);
        if (location.active() != active) {
            jdbc.update("UPDATE platform_location SET active = ? WHERE id = ? AND entity_id = ?",
                    active, locationId, entityId);
            jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                    actor.id(), "Location " + (active ? "activated: " : "deactivated: ")
                            + location.code() + " for entity " + entityId);
        }
    }

    @Override
    @Transactional
    public void assignLocationUnit(Actor actor, long entityId, long locationId, Long unitId) {
        requireAdmin(actor);
        lockHierarchy(entityId);
        Location location = lockLocation(actor, entityId, locationId);
        if (unitId != null && organizationUnits(actor, entityId).stream().noneMatch(unit -> unit.id() == unitId)) {
            throw new IllegalArgumentException("Unit not found in this entity.");
        }
        if (!Objects.equals(location.unitId(), unitId)) {
            jdbc.update("UPDATE platform_location SET unit_id = ? WHERE entity_id = ? AND id = ?", unitId, entityId, locationId);
            jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                    actor.id(), "Location unit changed: " + location.code() + " for entity " + entityId
                            + " from " + (location.unitId() == null ? "unassigned" : location.unitId())
                            + " to " + (unitId == null ? "unassigned" : unitId));
        }
    }

    @Override
    @Transactional
    public void setLocationAddress(Actor actor, long entityId, long locationId, String address) {
        requireAdmin(actor);
        if (address == null || address.strip().length() > 240) {
            throw new IllegalArgumentException("Enter an address of at most 240 characters.");
        }
        Location location = lockLocation(actor, entityId, locationId);
        String normalized = address.strip();
        if (!location.address().equals(normalized)) {
            jdbc.update("UPDATE platform_location SET address = ? WHERE entity_id = ? AND id = ?", normalized, entityId, locationId);
            jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                    actor.id(), "Location address changed: " + location.code() + " for entity " + entityId);
        }
    }

    private Location lockLocation(Actor actor, long entityId, long locationId) {
        legalEntity(actor, entityId);
        return jdbc.query("SELECT id, code, name, active, unit_id, address FROM platform_location WHERE entity_id = ? AND id = ? FOR UPDATE",
                (rs, row) -> new Location(rs.getLong("id"), rs.getString("code"), rs.getString("name"),
                        rs.getBoolean("active"), rs.getObject("unit_id", Long.class), rs.getString("address")), entityId, locationId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Location not found in this entity."));
    }

    private static String locationName(String name) {
        if (name == null || name.isBlank() || name.strip().length() > 120) {
            throw new IllegalArgumentException("Enter a location name between 1 and 120 characters.");
        }
        return name.strip();
    }

    @Override
    @Transactional
    public void sendNotification(Actor actor, long entityId, String recipient, String message) {
        requireAdmin(actor);
        legalEntity(actor, entityId);
        try {
            localActor(recipient);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Choose a valid recipient.", ex);
        }
        if (message == null || message.isBlank() || message.strip().length() > 240) {
            throw new IllegalArgumentException("Enter a message between 1 and 240 characters.");
        }
        jdbc.update("INSERT INTO local_notification (entity_id, recipient, message, created_at) VALUES (?, ?, ?, CURRENT_TIMESTAMP)",
                entityId, recipient, message.strip());
        jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                actor.id(), "Local notification sent to " + recipient + " for entity " + entityId);
    }

    @Override
    public List<Notification> inbox(Actor actor, long entityId) {
        legalEntity(actor, entityId);
        return jdbc.query("SELECT id, message, created_at, read_at FROM local_notification "
                        + "WHERE entity_id = ? AND recipient = ? ORDER BY id DESC LIMIT 100",
                (rs, row) -> new Notification(rs.getLong("id"), rs.getString("message"),
                        rs.getTimestamp("created_at").toInstant(),
                        rs.getTimestamp("read_at") == null ? null : rs.getTimestamp("read_at").toInstant()),
                entityId, actor.id());
    }

    @Override
    public long unreadNotificationCount(Actor actor, long entityId) {
        legalEntity(actor, entityId);
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM local_notification "
                + "WHERE entity_id = ? AND recipient = ? AND read_at IS NULL", Long.class, entityId, actor.id());
        return count == null ? 0 : count;
    }

    @Override
    public NotificationPage searchNotifications(Actor actor, long entityId, String text, int page, int size) {
        return searchNotifications(actor, entityId, text, NotificationReadStatus.ALL, page, size);
    }

    @Override
    public NotificationPage searchNotifications(Actor actor, long entityId, String text,
                                                NotificationReadStatus readStatus, int page, int size) {
        legalEntity(actor, entityId);
        if (text == null || text.length() > 100) {
            throw new IllegalArgumentException("Search text must be at most 100 characters.");
        }
        if (readStatus == null) {
            throw new IllegalArgumentException("Choose a notification read status.");
        }
        if (page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Invalid notification page or page size.");
        }
        String filter = switch (readStatus) {
            case ALL -> "";
            case READ -> " AND read_at IS NOT NULL";
            case UNREAD -> " AND read_at IS NULL";
        };
        List<Notification> entries = jdbc.query("SELECT id, message, created_at, read_at FROM local_notification "
                        + "WHERE entity_id = ? AND recipient = ? AND LOCATE(LOWER(?), LOWER(message)) > 0 "
                        + filter + " ORDER BY id DESC LIMIT ? OFFSET ?",
                (rs, row) -> new Notification(rs.getLong("id"), rs.getString("message"),
                        rs.getTimestamp("created_at").toInstant(),
                        rs.getTimestamp("read_at") == null ? null : rs.getTimestamp("read_at").toInstant()),
                entityId, actor.id(), text, size + 1, page * size);
        return new NotificationPage(entries.size() > size ? entries.subList(0, size) : entries,
                entries.size() > size && page < 1000);
    }

    @Override
    @Transactional
    public void markNotificationRead(Actor actor, long entityId, long notificationId) {
        legalEntity(actor, entityId);
        int updated = jdbc.update("UPDATE local_notification SET read_at = CURRENT_TIMESTAMP "
                        + "WHERE id = ? AND entity_id = ? AND recipient = ? AND read_at IS NULL",
                notificationId, entityId, actor.id());
        if (updated == 1) {
            jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                    actor.id(), "Local notification read: " + notificationId + " for entity " + entityId);
        } else {
            Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM local_notification "
                    + "WHERE id = ? AND entity_id = ? AND recipient = ?", Integer.class, notificationId, entityId, actor.id());
            if (count == null || count == 0) {
                throw new IllegalArgumentException("Notification not found.");
            }
        }
    }

    @Override
    public List<NumberSeries> numberSeries(Actor actor, long entityId) {
        requireAdmin(actor);
        legalEntity(actor, entityId);
        return jdbc.query("SELECT code, prefix, next_value FROM number_series WHERE entity_id = ? ORDER BY code",
                (rs, row) -> new NumberSeries(rs.getString("code"), rs.getString("prefix"), rs.getLong("next_value")),
                entityId);
    }

    @Override
    public NumberSeriesPage searchNumberSeries(Actor actor, long entityId, String text, int page, int size) {
        requireAdmin(actor);
        legalEntity(actor, entityId);
        if (text == null || text.length() > 100) {
            throw new IllegalArgumentException("Invalid number series search filter.");
        }
        if (page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Invalid number series page or page size.");
        }
        List<NumberSeries> entries = jdbc.query(
                "SELECT code, prefix, next_value FROM number_series WHERE entity_id = ? "
                        + "AND (LOCATE(LOWER(?), LOWER(code)) > 0 OR LOCATE(LOWER(?), LOWER(prefix)) > 0) "
                        + "ORDER BY code LIMIT ? OFFSET ?",
                (rs, row) -> new NumberSeries(rs.getString("code"), rs.getString("prefix"), rs.getLong("next_value")),
                entityId, text, text, size + 1, page * size);
        return new NumberSeriesPage(entries.size() > size ? entries.subList(0, size) : entries,
                entries.size() > size && page < 1000);
    }

    @Override
    @Transactional
    public void createNumberSeries(Actor actor, long entityId, String code, String prefix) {
        requireAdmin(actor);
        legalEntity(actor, entityId);
        validateSeriesPart(code, "Series code");
        validateSeriesPart(prefix, "Prefix");
        try {
            jdbc.update("INSERT INTO number_series (entity_id, code, prefix, next_value) VALUES (?, ?, ?, 1)",
                    entityId, code, prefix);
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Number series already exists.", ex);
        }
        jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                actor.id(), "Number series created: " + code + " for entity " + entityId);
    }

    @Override
    @Transactional
    public String allocateNumber(Actor actor, long entityId, String code, String requestKey) {
        requireAdmin(actor);
        legalEntity(actor, entityId);
        validateSeriesPart(code, "Series code");
        if (requestKey == null || !requestKey.matches("[A-Za-z0-9_-]{1,64}")) {
            throw new IllegalArgumentException("Request key must contain 1–64 letters, digits, hyphens or underscores.");
        }
        NumberSeries series = jdbc.query("SELECT code, prefix, next_value FROM number_series "
                        + "WHERE entity_id = ? AND code = ? FOR UPDATE",
                (rs, row) -> new NumberSeries(rs.getString("code"), rs.getString("prefix"), rs.getLong("next_value")),
                entityId, code).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Number series not found."));
        List<String> existing = jdbc.query("SELECT reference FROM number_allocation "
                        + "WHERE entity_id = ? AND series_code = ? AND request_key = ?",
                (rs, row) -> rs.getString("reference"), entityId, code, requestKey);
        if (!existing.isEmpty()) {
            return existing.getFirst();
        }
        if (series.nextValue() > 999999999L) {
            throw new IllegalArgumentException("Number series is exhausted.");
        }
        String reference = series.prefix() + series.nextValue();
        jdbc.update("INSERT INTO number_allocation (entity_id, series_code, request_key, sequence_value, reference) "
                        + "VALUES (?, ?, ?, ?, ?)", entityId, code, requestKey, series.nextValue(), reference);
        jdbc.update("UPDATE number_series SET next_value = next_value + 1 WHERE entity_id = ? AND code = ?",
                entityId, code);
        jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                actor.id(), "Number allocated: " + code + " " + reference + " for entity " + entityId);
        return reference;
    }

    private static void validateSeriesPart(String value, String label) {
        if (value == null || !value.matches("[A-Z0-9-]{1,20}")) {
            throw new IllegalArgumentException(label + " must contain 1–20 uppercase letters, digits or hyphens.");
        }
    }

    @Override
    public List<FiscalPeriod> fiscalPeriods(Actor actor, long entityId) {
        legalEntity(actor, entityId);
        return jdbc.query("SELECT id, name, starts_on, ends_on, status FROM fiscal_period "
                        + "WHERE entity_id = ? ORDER BY starts_on, id",
                (rs, row) -> new FiscalPeriod(rs.getLong("id"), rs.getString("name"),
                        rs.getObject("starts_on", LocalDate.class), rs.getObject("ends_on", LocalDate.class),
                        rs.getString("status").equals("CLOSED")), entityId);
    }

    @Override
    public List<FiscalYear> fiscalYears(Actor actor, long entityId) {
        legalEntity(actor, entityId);
        return jdbc.query("SELECT id, name, starts_on, ends_on FROM fiscal_year "
                        + "WHERE entity_id = ? ORDER BY starts_on, id",
                (rs, row) -> new FiscalYear(rs.getLong("id"), rs.getString("name"),
                        rs.getObject("starts_on", LocalDate.class), rs.getObject("ends_on", LocalDate.class)),
                entityId);
    }

    @Override
    public FiscalPeriodPage searchFiscalPeriods(Actor actor, long entityId, String text,
                                                FiscalPeriodStatus status, int page, int size) {
        legalEntity(actor, entityId);
        if (text == null || text.length() > 100 || status == null) {
            throw new IllegalArgumentException("Invalid fiscal period search filter.");
        }
        if (page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Invalid fiscal period page or page size.");
        }
        List<FiscalPeriod> entries = jdbc.query(
                "SELECT id, name, starts_on, ends_on, status FROM fiscal_period "
                        + "WHERE entity_id = ? AND LOCATE(LOWER(?), LOWER(name)) > 0 "
                        + "AND (? = 'ALL' OR status = ?) ORDER BY starts_on, id LIMIT ? OFFSET ?",
                (rs, row) -> new FiscalPeriod(rs.getLong("id"), rs.getString("name"),
                        rs.getObject("starts_on", LocalDate.class), rs.getObject("ends_on", LocalDate.class),
                        rs.getString("status").equals("CLOSED")),
                entityId, text, status.name(), status.name(), size + 1, page * size);
        return new FiscalPeriodPage(entries.size() > size ? entries.subList(0, size) : entries,
                entries.size() > size && page < 1000);
    }

    @Override
    public Optional<FiscalPeriod> fiscalPeriodOn(Actor actor, long entityId, LocalDate date) {
        legalEntity(actor, entityId);
        if (date == null) {
            throw new IllegalArgumentException("Enter a date.");
        }
        return jdbc.query("SELECT id, name, starts_on, ends_on, status FROM fiscal_period "
                        + "WHERE entity_id = ? AND starts_on <= ? AND ends_on >= ?",
                (rs, row) -> new FiscalPeriod(rs.getLong("id"), rs.getString("name"),
                        rs.getObject("starts_on", LocalDate.class), rs.getObject("ends_on", LocalDate.class),
                        rs.getString("status").equals("CLOSED")), entityId, date, date).stream().findFirst();
    }

    @Override
    public Optional<FiscalYear> fiscalYearOn(Actor actor, long entityId, LocalDate date) {
        legalEntity(actor, entityId);
        if (date == null) {
            throw new IllegalArgumentException("Enter a date.");
        }
        return jdbc.query("SELECT id, name, starts_on, ends_on FROM fiscal_year "
                        + "WHERE entity_id = ? AND starts_on <= ? AND ends_on >= ?",
                (rs, row) -> new FiscalYear(rs.getLong("id"), rs.getString("name"),
                        rs.getObject("starts_on", LocalDate.class), rs.getObject("ends_on", LocalDate.class)),
                entityId, date, date).stream().findFirst();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public FiscalPeriod requireOpenFiscalPeriodForPosting(Actor actor, long entityId, LocalDate date) {
        requireAdmin(actor);
        legalEntity(actor, entityId);
        if (date == null) {
            throw new IllegalArgumentException("Enter a posting date.");
        }
        FiscalPeriod period = jdbc.query("SELECT id, name, starts_on, ends_on, status FROM fiscal_period "
                        + "WHERE entity_id = ? AND starts_on <= ? AND ends_on >= ? FOR UPDATE",
                (rs, row) -> new FiscalPeriod(rs.getLong("id"), rs.getString("name"),
                        rs.getObject("starts_on", LocalDate.class), rs.getObject("ends_on", LocalDate.class),
                        rs.getString("status").equals("CLOSED")), entityId, date, date).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No fiscal period covers the posting date."));
        if (period.closed()) {
            throw new IllegalArgumentException("Fiscal period is closed.");
        }
        return period;
    }

    @Override
    @Transactional
    public void createFiscalPeriod(Actor actor, long entityId, String name, LocalDate startsOn, LocalDate endsOn) {
        requireAdmin(actor);
        if (name == null || name.isBlank() || name.strip().length() > 40) {
            throw new IllegalArgumentException("Enter a period name between 1 and 40 characters.");
        }
        if (startsOn == null || endsOn == null || startsOn.isAfter(endsOn)) {
            throw new IllegalArgumentException("Enter a valid start and end date.");
        }
        List<Long> locked = jdbc.query("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE",
                (rs, row) -> rs.getLong(1), entityId);
        if (locked.isEmpty()) {
            throw new IllegalArgumentException("Legal entity not found.");
        }
        Integer overlap = jdbc.queryForObject("SELECT COUNT(*) FROM fiscal_period "
                        + "WHERE entity_id = ? AND starts_on <= ? AND ends_on >= ?",
                Integer.class, entityId, endsOn, startsOn);
        if (overlap != null && overlap > 0) {
            throw new IllegalArgumentException("Fiscal period overlaps an existing period.");
        }
        try {
            jdbc.update("INSERT INTO fiscal_period (entity_id, name, starts_on, ends_on, status) VALUES (?, ?, ?, ?, 'OPEN')",
                    entityId, name.strip(), startsOn, endsOn);
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Fiscal period name already exists.", ex);
        }
        jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                actor.id(), "Fiscal period created: " + name.strip() + " for entity " + entityId);
    }

    @Override
    @Transactional
    public void createFiscalYear(Actor actor, long entityId, String name, LocalDate startsOn, LocalDate endsOn) {
        requireAdmin(actor);
        if (name == null || name.isBlank() || name.strip().length() > 40) {
            throw new IllegalArgumentException("Enter a fiscal year name between 1 and 40 characters.");
        }
        if (startsOn == null || endsOn == null || startsOn.isAfter(endsOn)) {
            throw new IllegalArgumentException("Enter a valid fiscal year start and end date.");
        }
        List<Long> locked = jdbc.query("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE",
                (rs, row) -> rs.getLong(1), entityId);
        if (locked.isEmpty()) {
            throw new IllegalArgumentException("Legal entity not found.");
        }
        Integer overlap = jdbc.queryForObject("SELECT COUNT(*) FROM fiscal_year "
                        + "WHERE entity_id = ? AND starts_on <= ? AND ends_on >= ?",
                Integer.class, entityId, endsOn, startsOn);
        if (overlap != null && overlap > 0) {
            throw new IllegalArgumentException("Fiscal year overlaps an existing fiscal year.");
        }
        String normalizedName = name.strip();
        try {
            jdbc.update("INSERT INTO fiscal_year (entity_id, name, starts_on, ends_on) VALUES (?, ?, ?, ?)",
                    entityId, normalizedName, startsOn, endsOn);
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Fiscal year name already exists.", ex);
        }
        jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                actor.id(), "Fiscal year created: " + normalizedName + " for entity " + entityId);
    }

    @Override
    @Transactional
    public void closeFiscalPeriod(Actor actor, long entityId, long periodId) {
        requireAdmin(actor);
        legalEntity(actor, entityId);
        int updated = jdbc.update("UPDATE fiscal_period SET status = 'CLOSED' WHERE id = ? AND entity_id = ? AND status = 'OPEN'",
                periodId, entityId);
        if (updated != 1) {
            throw new IllegalArgumentException("Fiscal period not found or already closed.");
        }
        jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                actor.id(), "Fiscal period closed: " + periodId + " for entity " + entityId);
    }

    private void requirePersona(Actor actor) {
        if (actor == null || actor.id() == null || actor.role() == null
                || jdbc.queryForObject("SELECT COUNT(*) FROM local_persona WHERE id = ? AND role = ? AND active = TRUE",
                Integer.class, actor.id(), actor.role().name()) == 0) {
            throw new SecurityException("Recognized local persona required.");
        }
    }

    private void requireAdmin(Actor actor) {
        if (actor == null || actor.id() == null || actor.role() != Actor.Role.ADMIN
                || jdbc.queryForObject("SELECT COUNT(*) FROM local_persona WHERE id = ? AND role = 'ADMIN' AND active = TRUE",
                Integer.class, actor.id()) == 0) {
            throw new SecurityException("Administrator role required.");
        }
    }
}
