// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.internal;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.service.api.ServiceSkillMappingEntry;
import org.kitchensink.erp.service.api.ServiceSkillMappingRevision;
import org.kitchensink.erp.service.api.ServiceSkillMappingService;
import org.kitchensink.erp.service.api.ServiceTicketSkillRequirement;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** JDBC persistence adapter for immutable Service-owned issue-code skill mappings. */
public class JdbcServiceSkillMappingService implements ServiceSkillMappingService {
    private static final String IDEMPOTENCY_KEY_PATTERN = "[A-Za-z0-9][A-Za-z0-9._/-]{0,79}";

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final ServiceEntityWriteLock entityWriteLock;

    /** Creates the mapping service with Service persistence, Platform authorization/audit and shared entity lock.
     * @param jdbc transaction-aware Service persistence
     * @param platform entity authorization and audit
     * @param entityWriteLock shared same-entity Service write lock
     */
    public JdbcServiceSkillMappingService(JdbcTemplate jdbc, PlatformService platform,
                                          ServiceEntityWriteLock entityWriteLock) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
        this.platform = Objects.requireNonNull(platform, "platform");
        this.entityWriteLock = Objects.requireNonNull(entityWriteLock, "entityWriteLock");
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ServiceSkillMappingRevision publishRevision(Actor actor, long entityId, String idempotencyKey,
                                                       List<ServiceSkillMappingEntry> entries) {
        requireAdministrator(actor);
        requireEntityAccess(actor, entityId);
        String key = idempotencyKey(idempotencyKey);
        List<ServiceSkillMappingEntry> normalizedEntries = normalizeEntries(entries);
        entityWriteLock.lock(entityId);

        Long replayRevision = revisionForKey(entityId, key);
        if (replayRevision != null) {
            ServiceSkillMappingRevision existing = loadRevision(entityId, replayRevision);
            if (!existing.entries().equals(normalizedEntries)) {
                throw new IllegalArgumentException("Skill mapping idempotency key was already used with different content");
            }
            return existing;
        }

        Optional<ServiceSkillMappingRevision> active = activeRevision(entityId);
        if (active.isPresent() && active.get().entries().equals(normalizedEntries)) {
            ServiceSkillMappingRevision existing = active.get();
            insertRequestKey(entityId, key, Long.parseLong(existing.revision()));
            platform.recordAuditEvent(actor, auditDescription(entityId, existing.revision(), normalizedEntries.size()));
            return existing;
        }

        long revision = nextRevision(entityId);
        jdbc.update("INSERT INTO service_skill_mapping_revision (entity_id, revision) VALUES (?, ?)",
                entityId, revision);
        insertEntries(entityId, revision, normalizedEntries);
        insertRequestKey(entityId, key, revision);
        platform.recordAuditEvent(actor, auditDescription(entityId, Long.toString(revision), normalizedEntries.size()));
        return new ServiceSkillMappingRevision(entityId, Long.toString(revision), normalizedEntries);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public Optional<ServiceSkillMappingRevision> activeRevision(Actor actor, long entityId) {
        requireEntityAccess(actor, entityId);
        return activeRevision(entityId);
    }

    /** Loads the active entity-local revision, if a publication exists. */
    private Optional<ServiceSkillMappingRevision> activeRevision(long entityId) {
        Long revision = jdbc.queryForObject("SELECT MAX(revision) FROM service_skill_mapping_revision"
                + " WHERE entity_id = ?", Long.class, entityId);
        return revision == null ? Optional.empty() : Optional.of(loadRevision(entityId, revision));
    }

    /** Loads a complete immutable revision and its ordered requirements. */
    private ServiceSkillMappingRevision loadRevision(long entityId, long revision) {
        Map<String, List<ServiceTicketSkillRequirement>> requirementsByCode = new LinkedHashMap<>();
        jdbc.query("SELECT mapping.issue_code, requirement.skill_reference,"
                        + " requirement.minimum_illustrative_level FROM service_skill_mapping_entry mapping"
                        + " LEFT JOIN service_skill_mapping_requirement requirement ON"
                        + " requirement.entity_id = mapping.entity_id AND requirement.revision = mapping.revision"
                        + " AND requirement.issue_code = mapping.issue_code WHERE mapping.entity_id = ?"
                        + " AND mapping.revision = ? ORDER BY mapping.issue_code, requirement.requirement_number",
                resultSet -> {
                    String issueCode = resultSet.getString("issue_code");
                    List<ServiceTicketSkillRequirement> requirements = requirementsByCode.computeIfAbsent(issueCode,
                            ignored -> new ArrayList<>());
                    String skillReference = resultSet.getString("skill_reference");
                    if (skillReference != null) {
                        requirements.add(new ServiceTicketSkillRequirement(skillReference,
                                resultSet.getString("minimum_illustrative_level")));
                    }
                }, entityId, revision);
        List<ServiceSkillMappingEntry> entries = requirementsByCode.entrySet().stream()
                .map(entry -> new ServiceSkillMappingEntry(entry.getKey(), entry.getValue()))
                .toList();
        return new ServiceSkillMappingRevision(entityId, Long.toString(revision), entries);
    }

    /** Finds the immutable revision associated with an entity-scoped idempotency key. */
    private Long revisionForKey(long entityId, String key) {
        List<Long> revisions = jdbc.query("SELECT revision FROM service_skill_mapping_request"
                        + " WHERE entity_id = ? AND idempotency_key = ?",
                (resultSet, row) -> resultSet.getLong("revision"), entityId, key);
        return revisions.isEmpty() ? null : revisions.getFirst();
    }

    /** Allocates the next decimal revision while the entity write lock is held. */
    private long nextRevision(long entityId) {
        Long lastRevision = jdbc.queryForObject("SELECT COALESCE(MAX(revision), 0)"
                + " FROM service_skill_mapping_revision WHERE entity_id = ?", Long.class, entityId);
        if (lastRevision == null || lastRevision == Long.MAX_VALUE) {
            throw new IllegalStateException("Service skill mapping revision cannot be incremented");
        }
        return lastRevision + 1;
    }

    /** Persists the normalized entries and their ordered requirements under a new immutable revision. */
    private void insertEntries(long entityId, long revision, List<ServiceSkillMappingEntry> entries) {
        for (ServiceSkillMappingEntry entry : entries) {
            jdbc.update("INSERT INTO service_skill_mapping_entry (entity_id, revision, issue_code) VALUES (?, ?, ?)",
                    entityId, revision, entry.issueCode());
            for (int index = 0; index < entry.requirements().size(); index++) {
                ServiceTicketSkillRequirement requirement = entry.requirements().get(index);
                jdbc.update("INSERT INTO service_skill_mapping_requirement (entity_id, revision, issue_code,"
                                + " requirement_number, skill_reference, minimum_illustrative_level)"
                                + " VALUES (?, ?, ?, ?, ?, ?)",
                        entityId, revision, entry.issueCode(), index + 1, requirement.skillReference(),
                        requirement.minimumIllustrativeLevel());
            }
        }
    }

    /** Records a key association separately so several keys may safely replay one unchanged revision. */
    private void insertRequestKey(long entityId, String key, long revision) {
        jdbc.update("INSERT INTO service_skill_mapping_request (entity_id, idempotency_key, revision)"
                        + " VALUES (?, ?, ?)", entityId, key, revision);
    }

    /** Validates and canonicalizes the full replacement entry set. */
    private List<ServiceSkillMappingEntry> normalizeEntries(List<ServiceSkillMappingEntry> entries) {
        Objects.requireNonNull(entries, "entries");
        List<ServiceSkillMappingEntry> normalized = List.copyOf(entries).stream()
                .sorted(Comparator.comparing(ServiceSkillMappingEntry::issueCode)).toList();
        if (normalized.stream().map(ServiceSkillMappingEntry::issueCode).distinct().count() != normalized.size()) {
            throw new IllegalArgumentException("A skill mapping revision cannot repeat an issue code");
        }
        return normalized;
    }

    /** Trims and validates an entity-scoped caller retry key. */
    private String idempotencyKey(String key) {
        Objects.requireNonNull(key, "idempotencyKey");
        String normalized = key.strip();
        if (!normalized.matches(IDEMPOTENCY_KEY_PATTERN)) {
            throw new IllegalArgumentException("Skill mapping idempotency key is invalid");
        }
        return normalized;
    }

    /** Builds bounded audit text without storing classification contents in the shared audit record. */
    private String auditDescription(long entityId, String revision, int entryCount) {
        return "Service skill mapping published for entity " + entityId + " revision " + revision
                + " entries " + entryCount;
    }

    /** Requires a demo administrator before a Service skill mapping write. */
    private void requireAdministrator(Actor actor) {
        Objects.requireNonNull(actor, "actor");
        if (actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only an administrator may publish service skill mappings");
        }
    }

    /** Verifies the selected legal entity through the public Platform API. */
    private void requireEntityAccess(Actor actor, long entityId) {
        Objects.requireNonNull(actor, "actor");
        if (entityId < 1 || platform.legalEntity(actor, entityId).id() != entityId) {
            throw new IllegalArgumentException("Legal entity does not exist");
        }
    }
}