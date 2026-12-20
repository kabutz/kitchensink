// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.projects.api.Project;
import org.kitchensink.erp.projects.api.ProjectCostSnapshot;
import org.kitchensink.erp.projects.api.ProjectCostSnapshotType;
import org.kitchensink.erp.projects.api.ProjectCostSourceKind;
import org.kitchensink.erp.projects.api.ProjectPage;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.kitchensink.erp.workflow.api.ProjectCostImportWorkflowService;
import org.kitchensink.erp.workflow.api.ProjectExpenseImport;
import org.kitchensink.erp.workforce.api.WorkforceApprovalStatus;
import org.kitchensink.erp.workforce.api.WorkforceExpenseClaim;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Coordinates approved Workforce expense claims into Projects cost snapshots with a Workflow-owned link. */
public class ProjectCostImportWorkflowServiceImpl implements ProjectCostImportWorkflowService {
    private static final Pattern KEY = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._:-]{0,99}");
    /** Platform local-persona identifier alphabet that Workforce records as {@code decidedBy}. */
    private static final Pattern PLATFORM_ACTOR = Pattern.compile("[a-z0-9][a-z0-9_-]{0,39}");
    private static final String SOURCE_KIND = ProjectCostSourceKind.EXPENSE_CLAIM.name();
    private static final int SNAPSHOT_PAGE_SIZE = 100;

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final ProjectsService projects;
    private final WorkforceService workforce;

    /** Creates the Workforce-to-Projects expense import coordinator.
     * @param jdbc shared transaction-aware JDBC access for the entity lock and the Workflow-owned link
     * @param platform entity authorization, functional currency and audit trail
     * @param projects owner of project targets and immutable cost snapshots
     * @param workforce authoritative source of approved expense claims
     */
    public ProjectCostImportWorkflowServiceImpl(JdbcTemplate jdbc, PlatformService platform,
                                                ProjectsService projects, WorkforceService workforce) {
        this.jdbc = Objects.requireNonNull(jdbc);
        this.platform = Objects.requireNonNull(platform);
        this.projects = Objects.requireNonNull(projects);
        this.workforce = Objects.requireNonNull(workforce);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ProjectExpenseImport importApprovedExpenseClaim(Actor actor, long entityId, long claimId, long projectId,
                                                           Long taskId, String idempotencyKey) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        requirePositive(claimId, "Expense claim");
        requirePositive(projectId, "Project");
        if (taskId != null) {
            requirePositive(taskId, "Project task");
        }
        String key = key(idempotencyKey);
        LegalEntity entity = platform.legalEntity(actor, entityId);
        // Serialize imports per entity with the same lock other owner modules take first.
        jdbc.queryForObject("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE", Long.class, entityId);

        StoredLink bySource = storedBySource(entityId, claimId);
        if (bySource != null) {
            if (bySource.projectId() != projectId || !Objects.equals(bySource.taskId(), taskId)
                    || !bySource.idempotencyKey().equals(key)) {
                throw new IllegalArgumentException("Expense claim was already imported with a different target or key.");
            }
            return result(actor, bySource);
        }
        if (storedByKey(entityId, key) != null) {
            throw new IllegalArgumentException("Import key was already used for a different expense claim.");
        }

        WorkforceExpenseClaim claim = approvedClaim(actor, entity, claimId);
        String approvedBy = approvedBy(claim.decidedBy());
        Project project = projects.project(actor, entityId, projectId);
        if (!entity.currency().equals(project.currency())) {
            throw new IllegalArgumentException("Project currency must equal the entity functional currency.");
        }
        ProjectCostSnapshot snapshot = projects.recordApprovedExpenseSnapshot(actor, entityId, projectId, taskId,
                ProjectCostSourceKind.EXPENSE_CLAIM, claim.id(), claim.id(), claim.reference(), claim.category(),
                claim.incurredOn(), claim.amount(), claim.currency(), claim.reference(), approvedBy, key);
        verifySnapshot(claim, approvedBy, projectId, taskId, key, snapshot);

        jdbc.update("INSERT INTO workflow_project_expense_import (entity_id, source_kind, claim_id, claim_reference, "
                        + "project_id, task_id, snapshot_id, idempotency_key, imported_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, SOURCE_KIND, claim.id(), claim.reference(), projectId, taskId, snapshot.id(), key,
                actor.id());
        StoredLink stored = storedBySource(entityId, claimId);
        platform.recordAuditEvent(actor, "Workflow imported approved Workforce expense claim " + claim.reference()
                + " (" + claim.id() + ") into project " + projectId
                + (taskId == null ? "" : " task " + taskId) + " as Projects cost snapshot " + snapshot.id()
                + " for " + snapshot.amount().toPlainString() + " " + snapshot.currency() + ".");
        return new ProjectExpenseImport(stored.id(), entityId, claim.id(), claim.reference(), projectId, taskId,
                key, actor.id(), snapshot);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
    public Optional<ProjectExpenseImport> projectExpenseImport(Actor actor, long entityId, long claimId) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        requirePositive(claimId, "Expense claim");
        platform.legalEntity(actor, entityId);
        StoredLink stored = storedBySource(entityId, claimId);
        return stored == null ? Optional.empty() : Optional.of(result(actor, stored));
    }

    private WorkforceExpenseClaim approvedClaim(Actor actor, LegalEntity entity, long claimId) {
        WorkforceExpenseClaim claim = workforce.expenseClaims(actor, entity.id()).stream()
                .filter(candidate -> candidate.id() == claimId).findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Expense claim does not exist in the selected legal entity."));
        if (claim.entityId() != entity.id()) {
            throw new IllegalArgumentException("Expense claim does not belong to the selected legal entity.");
        }
        if (claim.status() != WorkforceApprovalStatus.APPROVED || claim.decidedBy() == null
                || claim.decidedBy().isBlank()) {
            throw new IllegalArgumentException("Only approved Workforce expense claims can be imported.");
        }
        if (!entity.currency().equals(claim.currency())) {
            throw new IllegalArgumentException("Expense claim currency must equal the entity functional currency.");
        }
        return claim;
    }

    private void verifySnapshot(WorkforceExpenseClaim claim, String approvedBy, long projectId, Long taskId, String key,
                                ProjectCostSnapshot snapshot) {
        if (snapshot.entityId() != claim.entityId() || snapshot.projectId() != projectId
                || !Objects.equals(snapshot.taskId(), taskId) || snapshot.type() != ProjectCostSnapshotType.EXPENSE
                || snapshot.sourceKind() != ProjectCostSourceKind.EXPENSE_CLAIM
                || snapshot.sourceDocumentId() != claim.id() || snapshot.sourceLineId() != claim.id()
                || !claim.reference().equals(snapshot.sourceReference())
                || !claim.reference().equals(snapshot.approvalReference())
                || !approvedBy.equals(snapshot.approvedBy())
                || !claim.incurredOn().equals(snapshot.serviceDate())
                || snapshot.amount().compareTo(claim.amount()) != 0
                || !claim.currency().equals(snapshot.currency()) || !key.equals(snapshot.idempotencyKey())) {
            throw new IllegalStateException("Projects cost snapshot does not match the approved expense claim.");
        }
    }

    private ProjectExpenseImport result(Actor actor, StoredLink stored) {
        ProjectCostSnapshot snapshot = snapshot(actor, stored);
        return new ProjectExpenseImport(stored.id(), stored.entityId(), stored.claimId(), stored.claimReference(),
                stored.projectId(), stored.taskId(), stored.idempotencyKey(), stored.importedBy(), snapshot);
    }

    private ProjectCostSnapshot snapshot(Actor actor, StoredLink stored) {
        int page = 0;
        while (true) {
            ProjectPage<ProjectCostSnapshot> rows = projects.searchCostSnapshots(actor, stored.entityId(),
                    stored.projectId(), page, SNAPSHOT_PAGE_SIZE);
            for (ProjectCostSnapshot snapshot : rows.entries()) {
                if (snapshot.id() == stored.snapshotId()) {
                    return snapshot;
                }
            }
            if (!rows.hasNext()) {
                throw new IllegalStateException("Stored expense import has no matching Projects cost snapshot.");
            }
            page++;
        }
    }

    private StoredLink storedBySource(long entityId, long claimId) {
        return first(jdbc.query("SELECT * FROM workflow_project_expense_import "
                + "WHERE entity_id = ? AND source_kind = ? AND claim_id = ?", LINK_ROW, entityId, SOURCE_KIND, claimId));
    }

    private StoredLink storedByKey(long entityId, String key) {
        return first(jdbc.query("SELECT * FROM workflow_project_expense_import "
                + "WHERE entity_id = ? AND idempotency_key = ?", LINK_ROW, entityId, key));
    }

    private static StoredLink first(List<StoredLink> rows) {
        return rows.isEmpty() ? null : rows.getFirst();
    }

    /**
     * Maps the actual Workforce decider to the Projects approver reference, as accepted in contract
     * correction KS-REC-191: {@code ASCII_UPPER(decidedBy)}. The Platform and Projects alphabets differ
     * only by letter case, so the mapping is reversible with {@code toLowerCase(Locale.ROOT)}. A value
     * outside the Platform alphabet is rejected rather than repaired.
     *
     * @param decidedBy the approved claim's actual decider
     * @return the Projects {@code approvedBy} reference
     */
    static String approvedBy(String decidedBy) {
        if (decidedBy == null || !PLATFORM_ACTOR.matcher(decidedBy).matches()) {
            throw new IllegalArgumentException("Expense claim approver is not a valid Platform actor identifier.");
        }
        return decidedBy.toUpperCase(Locale.ROOT);
    }

    private static String key(String idempotencyKey) {
        if (idempotencyKey == null || !KEY.matcher(idempotencyKey).matches()) {
            throw new IllegalArgumentException("Import key must contain 1 to 100 supported characters.");
        }
        return idempotencyKey;
    }

    private static void requireAdministrator(Actor actor) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may import Workforce expense claims into Projects.");
        }
    }

    private static void requirePositive(long identifier, String label) {
        if (identifier < 1) {
            throw new IllegalArgumentException(label + " identifier must be positive.");
        }
    }

    private static final RowMapper<StoredLink> LINK_ROW = (rs, row) -> new StoredLink(rs.getLong("id"),
            rs.getLong("entity_id"), rs.getLong("claim_id"), rs.getString("claim_reference"),
            rs.getLong("project_id"), rs.getObject("task_id", Long.class), rs.getLong("snapshot_id"),
            rs.getString("idempotency_key"), rs.getString("imported_by"));

    private record StoredLink(long id, long entityId, long claimId, String claimReference, long projectId,
                              Long taskId, long snapshotId, String idempotencyKey, String importedBy) {}
}
