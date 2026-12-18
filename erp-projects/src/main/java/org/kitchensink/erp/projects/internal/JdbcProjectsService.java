// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.projects.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.kitchensink.erp.crm.api.CrmAccount;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.projects.api.Project;
import org.kitchensink.erp.projects.api.ProjectBillingPreview;
import org.kitchensink.erp.projects.api.ProjectBillingPreviewStatus;
import org.kitchensink.erp.projects.api.ProjectChangeRequest;
import org.kitchensink.erp.projects.api.ProjectChangeRequestStatus;
import org.kitchensink.erp.projects.api.ProjectCostSnapshot;
import org.kitchensink.erp.projects.api.ProjectCostSourceKind;
import org.kitchensink.erp.projects.api.ProjectCostSnapshotType;
import org.kitchensink.erp.projects.api.ProjectCostSummary;
import org.kitchensink.erp.projects.api.ProjectMilestone;
import org.kitchensink.erp.projects.api.ProjectMilestoneStatus;
import org.kitchensink.erp.projects.api.ProjectPage;
import org.kitchensink.erp.projects.api.ProjectResourceAllocation;
import org.kitchensink.erp.projects.api.ProjectStatus;
import org.kitchensink.erp.projects.api.ProjectTask;
import org.kitchensink.erp.projects.api.ProjectTaskDependency;
import org.kitchensink.erp.projects.api.ProjectTaskStatus;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Transactional;

/** JDBC implementation; all project-owned writes and audit events share one transaction. */
public class JdbcProjectsService implements ProjectsService {
    private static final RowMapper<Project> PROJECT_ROW = (rs, row) -> new Project(
            rs.getLong("id"), rs.getLong("entity_id"), rs.getString("reference"), rs.getString("name"),
            rs.getLong("customer_account_id"), rs.getString("customer_reference_snapshot"),
            rs.getString("customer_name_snapshot"), rs.getDate("starts_on").toLocalDate(),
            rs.getDate("ends_on").toLocalDate(), rs.getBigDecimal("budget_amount"),
            rs.getString("currency"), ProjectStatus.valueOf(rs.getString("status")),
            rs.getObject("created_at", OffsetDateTime.class).toInstant(),
            rs.getBigDecimal("baseline_budget_amount"), rs.getDate("baseline_ends_on").toLocalDate());

    private static final RowMapper<ProjectTask> TASK_ROW = (rs, row) -> {
        long parentId = rs.getLong("parent_task_id");
        Long parentTaskId = rs.wasNull() ? null : parentId;
        return new ProjectTask(rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("project_id"),
                rs.getString("reference"), rs.getString("name"), parentTaskId,
                rs.getDate("starts_on").toLocalDate(), rs.getDate("ends_on").toLocalDate(),
                rs.getBigDecimal("planned_hours"), ProjectTaskStatus.valueOf(rs.getString("status")),
                rs.getObject("created_at", OffsetDateTime.class).toInstant());
    };

    private static final RowMapper<ProjectTaskDependency> DEPENDENCY_ROW = (rs, row) ->
            new ProjectTaskDependency(rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("project_id"),
                    rs.getLong("predecessor_task_id"), rs.getLong("successor_task_id"),
                    rs.getObject("created_at", OffsetDateTime.class).toInstant());

    private static final RowMapper<ProjectResourceAllocation> RESOURCE_ALLOCATION_ROW = (rs, row) ->
            new ProjectResourceAllocation(rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("project_id"),
                    rs.getLong("task_id"), rs.getString("reference"), rs.getString("resource_reference"),
                    rs.getString("task_reference"), rs.getString("task_name"),
                    rs.getDate("starts_on").toLocalDate(), rs.getDate("ends_on").toLocalDate(),
                    rs.getBigDecimal("allocated_hours"), rs.getString("idempotency_key"),
                    rs.getString("created_by"), rs.getObject("created_at", OffsetDateTime.class).toInstant());

    private static final RowMapper<ProjectChangeRequest> CHANGE_REQUEST_ROW = (rs, row) -> {
        OffsetDateTime resolvedAt = rs.getObject("resolved_at", OffsetDateTime.class);
        return new ProjectChangeRequest(rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("project_id"),
                rs.getString("reference"), rs.getString("reason"), rs.getBigDecimal("baseline_budget_amount"),
                rs.getDate("baseline_ends_on").toLocalDate(), rs.getBigDecimal("budget_before"),
                rs.getDate("ends_on_before").toLocalDate(), rs.getBigDecimal("budget_delta"),
                rs.getDate("requested_ends_on").toLocalDate(),
                ProjectChangeRequestStatus.valueOf(rs.getString("status")), rs.getString("submitted_by"),
                rs.getObject("submitted_at", OffsetDateTime.class).toInstant(), rs.getString("resolved_by"),
                rs.getString("resolution_note"), rs.getString("resolution_idempotency_key"),
                resolvedAt == null ? null : resolvedAt.toInstant(), rs.getString("idempotency_key"));
    };

    private static final RowMapper<ProjectMilestone> MILESTONE_ROW = (rs, row) -> {
        java.sql.Date acceptedDate = rs.getDate("accepted_on");
        return new ProjectMilestone(rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("project_id"),
                rs.getString("reference"), rs.getString("name"), rs.getDate("due_on").toLocalDate(),
                rs.getBigDecimal("billing_amount"), rs.getString("currency"),
                ProjectMilestoneStatus.valueOf(rs.getString("status")),
                acceptedDate == null ? null : acceptedDate.toLocalDate(), rs.getString("acceptance_note"),
                rs.getString("accepted_by"), rs.getString("acceptance_idempotency_key"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant());
    };

    private static final RowMapper<ProjectBillingPreview> BILLING_PREVIEW_ROW = (rs, row) ->
            new ProjectBillingPreview(rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("project_id"),
                    rs.getLong("milestone_id"), rs.getString("project_reference"),
                    rs.getLong("customer_account_id"), rs.getString("customer_reference"),
                    rs.getString("milestone_reference"), rs.getString("milestone_name"),
                    rs.getString("accepted_by"), rs.getBigDecimal("amount"), rs.getString("currency"),
                    rs.getDate("accepted_on").toLocalDate(),
                    ProjectBillingPreviewStatus.valueOf(rs.getString("status")),
                    rs.getString("idempotency_key"), rs.getObject("created_at", OffsetDateTime.class).toInstant());

    private static final RowMapper<ProjectCostSnapshot> COST_SNAPSHOT_ROW = (rs, row) -> {
        long taskId = rs.getLong("task_id");
        Long task = rs.wasNull() ? null : taskId;
        long correctedId = rs.getLong("corrects_snapshot_id");
        Long corrects = rs.wasNull() ? null : correctedId;
        return new ProjectCostSnapshot(rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("project_id"),
                task, ProjectCostSnapshotType.valueOf(rs.getString("cost_type")),
                ProjectCostSourceKind.valueOf(rs.getString("source_kind")),
                rs.getLong("source_document_id"), rs.getLong("source_line_id"), rs.getString("source_reference"),
                rs.getString("resource_reference"), rs.getString("description"),
                rs.getDate("service_date").toLocalDate(), rs.getBigDecimal("quantity"),
                rs.getBigDecimal("amount"), rs.getString("currency"), corrects,
                rs.getString("approval_reference"), rs.getString("approved_by"),
                rs.getString("idempotency_key"), rs.getObject("created_at", OffsetDateTime.class).toInstant());
    };

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final CrmService crm;
    private final Clock clock;

    /** Creates a Projects service with transaction-aware public collaborators. */
    public JdbcProjectsService(JdbcTemplate jdbc, PlatformService platform, CrmService crm, Clock clock) {
        this.jdbc = jdbc;
        this.platform = platform;
        this.crm = crm;
        this.clock = clock;
    }

    @Override
    @Transactional
    public long createProject(Actor actor, long entityId, String reference, String name, long customerAccountId,
                              LocalDate startsOn, LocalDate endsOn, BigDecimal budgetAmount,
                              String idempotencyKey) {
        requireAdministrator(actor);
        LegalEntity entity = platform.legalEntity(actor, entityId);
        String projectReference = reference(reference);
        String projectName = text(name, 160, "Project name");
        dateRange(startsOn, endsOn, "Project");
        BigDecimal budget = amount(budgetAmount, "Budget");
        String key = idempotencyKey(idempotencyKey);
        CrmAccount customer = crm.account(actor, entityId, customerAccountId);
        if (customer.customerIdentifier() == null || customer.customerIdentifier().isBlank()
                || customer.mergedIntoAccountId() != null) {
            throw new IllegalArgumentException("Select an unmerged CRM customer account.");
        }

        Project existing = projectForIdempotency(entityId, key);
        if (existing != null) {
            if (existing.reference().equals(projectReference) && existing.name().equals(projectName)
                    && existing.customerAccountId() == customerAccountId
                    && existing.startsOn().equals(startsOn) && existing.baselineEndsOn().equals(endsOn)
                    && existing.baselineBudgetAmount().compareTo(budget) == 0
                    && existing.currency().equals(entity.currency())) {
                return existing.id();
            }
            throw new IllegalArgumentException("The project idempotency key was already used with a different payload.");
        }
        if (exists("SELECT id FROM projects_project WHERE entity_id = ? AND reference = ?",
                entityId, projectReference)) {
            throw new IllegalArgumentException("Project reference already exists in this legal entity.");
        }

        Instant now = clock.instant();
        long projectId = insert("""
                INSERT INTO projects_project (entity_id, reference, name, customer_account_id,
                    customer_reference_snapshot, customer_name_snapshot, starts_on, ends_on,
                    budget_amount, baseline_budget_amount, baseline_ends_on, currency, status,
                    idempotency_key, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?, ?)
                """, statement -> {
            statement.setLong(1, entityId);
            statement.setString(2, projectReference);
            statement.setString(3, projectName);
            statement.setLong(4, customerAccountId);
            statement.setString(5, customer.reference());
            statement.setString(6, customer.name());
            statement.setObject(7, startsOn);
            statement.setObject(8, endsOn);
            statement.setBigDecimal(9, budget);
            statement.setBigDecimal(10, budget);
            statement.setObject(11, endsOn);
            statement.setString(12, entity.currency());
            statement.setString(13, key);
            statement.setString(14, actor.id());
            statement.setObject(15, offset(now));
        });
        addEvent(entityId, projectId, "PROJECT_CREATED", "Project opened in ACTIVE state.", actor, now);
        platform.recordAuditEvent(actor, "Project created: " + projectReference + " (entity " + entityId + ")");
        return projectId;
    }

    @Override
    @Transactional(readOnly = true)
    public Project project(Actor actor, long entityId, long projectId) {
        platform.legalEntity(actor, entityId);
        return requireProject(entityId, projectId);
    }

    @Override
    @Transactional(readOnly = true)
    public ProjectPage<Project> searchProjects(Actor actor, long entityId, String text,
                                               ProjectStatus status, int page, int size) {
        platform.legalEntity(actor, entityId);
        validatePage(text, page, size);
        StringBuilder sql = new StringBuilder("SELECT * FROM projects_project WHERE entity_id = ?");
        List<Object> parameters = new ArrayList<>();
        parameters.add(entityId);
        if (status != null) {
            sql.append(" AND status = ?");
            parameters.add(status.name());
        }
        String search = text.trim();
        if (!search.isEmpty()) {
            sql.append(" AND (LOWER(reference) LIKE ? ESCAPE '!' OR LOWER(name) LIKE ? ESCAPE '!')");
            String pattern = "%" + escapeLike(search.toLowerCase()) + "%";
            parameters.add(pattern);
            parameters.add(pattern);
        }
        sql.append(" ORDER BY id LIMIT ? OFFSET ?");
        parameters.add(size + 1);
        parameters.add((long) page * size);
        List<Project> results = jdbc.query(sql.toString(), PROJECT_ROW, parameters.toArray());
        return page(results, size);
    }

    @Override
    @Transactional
    public long addTask(Actor actor, long entityId, long projectId, String reference, String name,
                        Long parentTaskId, LocalDate startsOn, LocalDate endsOn, BigDecimal plannedHours) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        Project project = requireProject(entityId, projectId);
        requireActive(project);
        String taskReference = reference(reference);
        String taskName = text(name, 160, "Task name");
        dateRange(startsOn, endsOn, "Task");
        if (startsOn.isBefore(project.startsOn()) || endsOn.isAfter(project.endsOn())) {
            throw new IllegalArgumentException("Task dates must fit within the inclusive project dates.");
        }
        BigDecimal hours = hours(plannedHours);
        if (parentTaskId != null) {
            ProjectTask parent = requireTask(entityId, projectId, parentTaskId);
            if (startsOn.isBefore(parent.startsOn()) || endsOn.isAfter(parent.endsOn())) {
                throw new IllegalArgumentException("Child task dates must fit within the inclusive parent task dates.");
            }
        }
        if (exists("SELECT id FROM projects_task WHERE entity_id = ? AND reference = ?",
                entityId, taskReference)) {
            throw new IllegalArgumentException("Task reference already exists in this legal entity.");
        }
        Instant now = clock.instant();
        long taskId = insert("""
                INSERT INTO projects_task (entity_id, project_id, reference, name, parent_task_id,
                    starts_on, ends_on, planned_hours, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, statement -> {
            statement.setLong(1, entityId);
            statement.setLong(2, projectId);
            statement.setString(3, taskReference);
            statement.setString(4, taskName);
            if (parentTaskId == null) {
                statement.setNull(5, java.sql.Types.BIGINT);
            } else {
                statement.setLong(5, parentTaskId);
            }
            statement.setObject(6, startsOn);
            statement.setObject(7, endsOn);
            statement.setBigDecimal(8, hours);
            statement.setString(9, actor.id());
            statement.setObject(10, offset(now));
        });
        addEvent(entityId, projectId, "TASK_ADDED", "Task " + taskReference + " added.", actor, now);
        platform.recordAuditEvent(actor, "Project task added: " + taskReference + " to "
                + project.reference() + " (entity " + entityId + ")");
        return taskId;
    }

    @Override
    @Transactional(readOnly = true)
    public ProjectPage<ProjectTask> searchTasks(Actor actor, long entityId, long projectId,
                                                String text, int page, int size) {
        platform.legalEntity(actor, entityId);
        requireProject(entityId, projectId);
        validatePage(text, page, size);
        StringBuilder sql = new StringBuilder(
                "SELECT * FROM projects_task WHERE entity_id = ? AND project_id = ?");
        List<Object> parameters = new ArrayList<>();
        parameters.add(entityId);
        parameters.add(projectId);
        String search = text.trim();
        if (!search.isEmpty()) {
            sql.append(" AND (LOWER(reference) LIKE ? ESCAPE '!' OR LOWER(name) LIKE ? ESCAPE '!')");
            String pattern = "%" + escapeLike(search.toLowerCase()) + "%";
            parameters.add(pattern);
            parameters.add(pattern);
        }
        sql.append(" ORDER BY id LIMIT ? OFFSET ?");
        parameters.add(size + 1);
        parameters.add((long) page * size);
        List<ProjectTask> results = jdbc.query(sql.toString(), TASK_ROW, parameters.toArray());
        return page(results, size);
    }

    @Override
    @Transactional
    public long createResourceAllocation(Actor actor, long entityId, long projectId, long taskId,
                                        String reference, String resourceReference, LocalDate startsOn,
                                        LocalDate endsOn, BigDecimal allocatedHours, String idempotencyKey) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        lockProject(entityId, projectId);
        Project project = requireProject(entityId, projectId);
        requireActive(project);
        ProjectTask task = requireTask(entityId, projectId, taskId);
        String allocationReference = reference(reference);
        String resource = reference(resourceReference);
        dateRange(startsOn, endsOn, "Allocation");
        if (startsOn.isBefore(task.startsOn()) || endsOn.isAfter(task.endsOn())) {
            throw new IllegalArgumentException("Allocation dates must fit within the inclusive task dates.");
        }
        BigDecimal hours = hours(allocatedHours);
        String key = idempotencyKey(idempotencyKey);

        ProjectResourceAllocation existing = resourceAllocationForIdempotency(entityId, key);
        if (existing != null) {
            if (existing.projectId() == projectId && existing.taskId() == taskId
                    && existing.reference().equals(allocationReference)
                    && existing.resourceReference().equals(resource)
                    && existing.startsOn().equals(startsOn) && existing.endsOn().equals(endsOn)
                    && existing.allocatedHours().compareTo(hours) == 0) {
                return existing.id();
            }
            throw new IllegalArgumentException("The allocation idempotency key was already used with a different payload.");
        }
        if (task.status() == ProjectTaskStatus.COMPLETE) {
            throw new IllegalStateException("Completed tasks cannot receive resource allocations.");
        }
        if (exists("SELECT id FROM projects_resource_allocation WHERE entity_id = ? AND reference = ?",
                entityId, allocationReference)) {
            throw new IllegalArgumentException("Allocation reference already exists in this legal entity.");
        }
        BigDecimal allocated = jdbc.queryForObject("""
                SELECT COALESCE(SUM(allocated_hours), 0.00) FROM projects_resource_allocation
                WHERE entity_id = ? AND project_id = ? AND task_id = ?
                """, BigDecimal.class, entityId, projectId, taskId);
        if (allocated.add(hours).compareTo(task.plannedHours()) > 0) {
            throw new IllegalArgumentException("Task allocations cannot exceed the planned task hours.");
        }

        Instant now = clock.instant();
        long allocationId = insert("""
                INSERT INTO projects_resource_allocation (entity_id, project_id, task_id, reference,
                    resource_reference, task_reference, task_name, starts_on, ends_on, allocated_hours,
                    idempotency_key, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, statement -> {
            statement.setLong(1, entityId);
            statement.setLong(2, projectId);
            statement.setLong(3, taskId);
            statement.setString(4, allocationReference);
            statement.setString(5, resource);
            statement.setString(6, task.reference());
            statement.setString(7, task.name());
            statement.setObject(8, startsOn);
            statement.setObject(9, endsOn);
            statement.setBigDecimal(10, hours);
            statement.setString(11, key);
            statement.setString(12, actor.id());
            statement.setObject(13, offset(now));
        });
        addEvent(entityId, projectId, "RESOURCE_ALLOCATED",
                "Allocation " + allocationReference + " assigned " + hours + " hours to task " + task.reference() + ".",
                actor, now);
        platform.recordAuditEvent(actor, "Project resource allocation added: " + allocationReference
                + " to " + project.reference() + " (entity " + entityId + ")");
        return allocationId;
    }

    @Override
    @Transactional(readOnly = true)
    public ProjectPage<ProjectResourceAllocation> searchResourceAllocations(Actor actor, long entityId,
                                                                             long projectId, String text,
                                                                             int page, int size) {
        platform.legalEntity(actor, entityId);
        requireProject(entityId, projectId);
        validatePage(text, page, size);
        StringBuilder sql = new StringBuilder("""
                SELECT * FROM projects_resource_allocation WHERE entity_id = ? AND project_id = ?
                """);
        List<Object> parameters = new ArrayList<>();
        parameters.add(entityId);
        parameters.add(projectId);
        String search = text.trim();
        if (!search.isEmpty()) {
            sql.append(" AND (LOWER(reference) LIKE ? ESCAPE '!' OR LOWER(resource_reference) LIKE ? ESCAPE '!'");
            sql.append(" OR LOWER(task_reference) LIKE ? ESCAPE '!' OR LOWER(task_name) LIKE ? ESCAPE '!')");
            String pattern = "%" + escapeLike(search.toLowerCase()) + "%";
            parameters.add(pattern);
            parameters.add(pattern);
            parameters.add(pattern);
            parameters.add(pattern);
        }
        sql.append(" ORDER BY id LIMIT ? OFFSET ?");
        parameters.add(size + 1);
        parameters.add((long) page * size);
        List<ProjectResourceAllocation> results = jdbc.query(sql.toString(), RESOURCE_ALLOCATION_ROW,
                parameters.toArray());
        return page(results, size);
    }

    @Override
    @Transactional
    public ProjectChangeRequest submitChangeRequest(Actor actor, long entityId, long projectId,
                                                    String reference, String reason, BigDecimal budgetDelta,
                                                    LocalDate requestedEndsOn, String idempotencyKey) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        lockProject(entityId, projectId);
        Project project = requireProject(entityId, projectId);
        requireActive(project);
        String requestReference = reference(reference);
        String requestReason = text(reason, 500, "Change request reason");
        BigDecimal delta = signedAmount(budgetDelta, "Budget adjustment");
        String key = idempotencyKey(idempotencyKey);

        ProjectChangeRequest existing = changeRequestForIdempotency(entityId, key);
        if (existing != null) {
            if (existing.projectId() == projectId && existing.reference().equals(requestReference)
                    && existing.reason().equals(requestReason) && existing.budgetDelta().compareTo(delta) == 0
                    && existing.requestedEndsOn().equals(requestedEndsOn)) {
                return existing;
            }
            throw new IllegalArgumentException("The change request idempotency key was already used with a different payload.");
        }
        if (requestedEndsOn == null || requestedEndsOn.isBefore(project.endsOn())) {
            throw new IllegalArgumentException("A requested project end date may only extend or retain the current end date.");
        }
        if (delta.signum() == 0 && requestedEndsOn.equals(project.endsOn())) {
            throw new IllegalArgumentException("A change request must change the budget or extend the schedule.");
        }
        amount(project.budgetAmount().add(delta), "Revised budget");
        if (exists("SELECT id FROM projects_change_request WHERE entity_id = ? AND reference = ?",
                entityId, requestReference)) {
            throw new IllegalArgumentException("Change request reference already exists in this legal entity.");
        }
        if (exists("""
                SELECT id FROM projects_change_request
                WHERE entity_id = ? AND project_id = ? AND status = 'SUBMITTED'
                """, entityId, projectId)) {
            throw new IllegalStateException("Resolve the project's submitted change request before submitting another.");
        }

        Instant now = clock.instant();
        long requestId = insert("""
                INSERT INTO projects_change_request (entity_id, project_id, reference, reason,
                    baseline_budget_amount, baseline_ends_on, budget_before, ends_on_before,
                    budget_delta, requested_ends_on, status, submitted_by, submitted_at, idempotency_key)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'SUBMITTED', ?, ?, ?)
                """, statement -> {
            statement.setLong(1, entityId);
            statement.setLong(2, projectId);
            statement.setString(3, requestReference);
            statement.setString(4, requestReason);
            statement.setBigDecimal(5, project.baselineBudgetAmount());
            statement.setObject(6, project.baselineEndsOn());
            statement.setBigDecimal(7, project.budgetAmount());
            statement.setObject(8, project.endsOn());
            statement.setBigDecimal(9, delta);
            statement.setObject(10, requestedEndsOn);
            statement.setString(11, actor.id());
            statement.setObject(12, offset(now));
            statement.setString(13, key);
        });
        addEvent(entityId, projectId, "CHANGE_REQUEST_SUBMITTED",
                "Change request " + requestReference + " submitted.", actor, now);
        platform.recordAuditEvent(actor, "Project change request submitted: " + requestReference
                + " for " + project.reference() + " (entity " + entityId + ")");
        return requireChangeRequest(entityId, projectId, requestId);
    }

    @Override
    @Transactional
    public ProjectChangeRequest resolveChangeRequest(Actor actor, long entityId, long projectId,
                                                       long changeRequestId, boolean approve,
                                                       String resolutionNote, String idempotencyKey) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        lockProject(entityId, projectId);
        Project project = requireProject(entityId, projectId);
        requireActive(project);
        ProjectChangeRequest request = requireChangeRequest(entityId, projectId, changeRequestId);
        String note = text(resolutionNote, 500, "Resolution note");
        String key = idempotencyKey(idempotencyKey);
        ProjectChangeRequestStatus decision = approve
                ? ProjectChangeRequestStatus.APPROVED : ProjectChangeRequestStatus.REJECTED;
        if (request.status() != ProjectChangeRequestStatus.SUBMITTED) {
            if (request.status() == decision && request.resolutionNote().equals(note)
                    && request.resolutionIdempotencyKey().equals(key)) {
                return request;
            }
            throw new IllegalStateException("The change request has already been resolved with a different decision.");
        }
        if (approve) {
            if (project.budgetAmount().compareTo(request.budgetBefore()) != 0
                    || !project.endsOn().equals(request.endsOnBefore())
                    || project.baselineBudgetAmount().compareTo(request.baselineBudgetAmount()) != 0
                    || !project.baselineEndsOn().equals(request.baselineEndsOn())) {
                throw new IllegalStateException("Project budget or schedule changed after the request was submitted.");
            }
            BigDecimal revisedBudget = amount(project.budgetAmount().add(request.budgetDelta()), "Revised budget");
            jdbc.update("""
                    UPDATE projects_project SET budget_amount = ?, ends_on = ?
                    WHERE entity_id = ? AND id = ?
                    """, revisedBudget, request.requestedEndsOn(), entityId, projectId);
        }
        Instant now = clock.instant();
        jdbc.update("""
                UPDATE projects_change_request SET status = ?, resolved_by = ?, resolution_note = ?,
                    resolution_idempotency_key = ?, resolved_at = ?
                WHERE entity_id = ? AND project_id = ? AND id = ? AND status = 'SUBMITTED'
                """, decision.name(), actor.id(), note, key, offset(now), entityId, projectId, changeRequestId);
        addEvent(entityId, projectId, "CHANGE_REQUEST_" + decision.name(),
                "Change request " + request.reference() + " " + decision.name().toLowerCase() + ".", actor, now);
        platform.recordAuditEvent(actor, "Project change request " + decision.name().toLowerCase() + ": "
                + request.reference() + " (entity " + entityId + ")");
        return requireChangeRequest(entityId, projectId, changeRequestId);
    }

    @Override
    @Transactional(readOnly = true)
    public ProjectPage<ProjectChangeRequest> searchChangeRequests(Actor actor, long entityId, long projectId,
                                                                  String text, int page, int size) {
        platform.legalEntity(actor, entityId);
        requireProject(entityId, projectId);
        validatePage(text, page, size);
        StringBuilder sql = new StringBuilder("""
                SELECT * FROM projects_change_request WHERE entity_id = ? AND project_id = ?
                """);
        List<Object> parameters = new ArrayList<>();
        parameters.add(entityId);
        parameters.add(projectId);
        String search = text.trim();
        if (!search.isEmpty()) {
            sql.append(" AND (LOWER(reference) LIKE ? ESCAPE '!' OR LOWER(reason) LIKE ? ESCAPE '!')");
            String pattern = "%" + escapeLike(search.toLowerCase()) + "%";
            parameters.add(pattern);
            parameters.add(pattern);
        }
        sql.append(" ORDER BY id LIMIT ? OFFSET ?");
        parameters.add(size + 1);
        parameters.add((long) page * size);
        List<ProjectChangeRequest> results = jdbc.query(sql.toString(), CHANGE_REQUEST_ROW, parameters.toArray());
        return page(results, size);
    }

    @Override
    @Transactional
    public long addTaskDependency(Actor actor, long entityId, long projectId,
                                  long predecessorTaskId, long successorTaskId) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        lockProject(entityId, projectId);
        Project project = requireProject(entityId, projectId);
        requireActive(project);
        ProjectTask predecessor = requireTask(entityId, projectId, predecessorTaskId);
        ProjectTask successor = requireTask(entityId, projectId, successorTaskId);
        if (predecessorTaskId == successorTaskId) {
            throw new IllegalStateException("A task cannot depend on itself.");
        }
        List<ProjectTaskDependency> existing = jdbc.query("""
                SELECT * FROM projects_task_dependency
                WHERE entity_id = ? AND project_id = ? AND predecessor_task_id = ? AND successor_task_id = ?
                """, DEPENDENCY_ROW, entityId, projectId, predecessorTaskId, successorTaskId);
        if (!existing.isEmpty()) {
            return existing.getFirst().id();
        }
        if (predecessor.status() != ProjectTaskStatus.PLANNED || successor.status() != ProjectTaskStatus.PLANNED) {
            throw new IllegalStateException("Dependencies cannot be changed after task work starts.");
        }
        if (hasPath(entityId, projectId, successorTaskId, predecessorTaskId)) {
            throw new IllegalStateException("Task dependency would create a cycle.");
        }
        if (!predecessor.endsOn().isBefore(successor.startsOn())) {
            throw new IllegalStateException("Predecessor must finish before the successor start date.");
        }
        Instant now = clock.instant();
        long dependencyId = insert("""
                INSERT INTO projects_task_dependency (entity_id, project_id, predecessor_task_id,
                    successor_task_id, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """, statement -> {
            statement.setLong(1, entityId);
            statement.setLong(2, projectId);
            statement.setLong(3, predecessorTaskId);
            statement.setLong(4, successorTaskId);
            statement.setString(5, actor.id());
            statement.setObject(6, offset(now));
        });
        addEvent(entityId, projectId, "DEPENDENCY_ADDED",
                "Dependency " + predecessor.reference() + " -> " + successor.reference() + " added.", actor, now);
        platform.recordAuditEvent(actor, "Project task dependency added: " + predecessor.reference() + " -> "
                + successor.reference() + " in " + project.reference() + " (entity " + entityId + ")");
        return dependencyId;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProjectTaskDependency> taskDependencies(Actor actor, long entityId, long projectId) {
        platform.legalEntity(actor, entityId);
        requireProject(entityId, projectId);
        return jdbc.query("""
                SELECT * FROM projects_task_dependency
                WHERE entity_id = ? AND project_id = ?
                ORDER BY predecessor_task_id, successor_task_id
                """, DEPENDENCY_ROW, entityId, projectId);
    }

    @Override
    @Transactional
    public ProjectTask changeTaskStatus(Actor actor, long entityId, long projectId, long taskId,
                                        ProjectTaskStatus status) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        lockProject(entityId, projectId);
        Project project = requireProject(entityId, projectId);
        requireActive(project);
        ProjectTask task = requireTask(entityId, projectId, taskId);
        if (status == null) {
            throw new IllegalArgumentException("Task status is required.");
        }
        if (task.status() == status) {
            return task;
        }
        if (!((task.status() == ProjectTaskStatus.PLANNED && status == ProjectTaskStatus.IN_PROGRESS)
                || (task.status() == ProjectTaskStatus.IN_PROGRESS && status == ProjectTaskStatus.COMPLETE))) {
            throw new IllegalStateException("Tasks can only move PLANNED -> IN_PROGRESS -> COMPLETE.");
        }
        if (status == ProjectTaskStatus.IN_PROGRESS && exists("""
                SELECT d.id FROM projects_task_dependency d
                JOIN projects_task predecessor ON predecessor.entity_id = d.entity_id
                    AND predecessor.project_id = d.project_id AND predecessor.id = d.predecessor_task_id
                WHERE d.entity_id = ? AND d.project_id = ? AND d.successor_task_id = ?
                    AND predecessor.status <> 'COMPLETE'
                """, entityId, projectId, taskId)) {
            throw new IllegalStateException("All predecessor tasks must be complete before work starts.");
        }
        if (status == ProjectTaskStatus.COMPLETE && exists("""
                SELECT id FROM projects_task
                WHERE entity_id = ? AND project_id = ? AND parent_task_id = ? AND status <> 'COMPLETE'
                """, entityId, projectId, taskId)) {
            throw new IllegalStateException("All child tasks must be complete before the parent completes.");
        }
        Instant now = clock.instant();
        jdbc.update("UPDATE projects_task SET status = ? WHERE entity_id = ? AND project_id = ? AND id = ?",
                status.name(), entityId, projectId, taskId);
        addEvent(entityId, projectId, "TASK_STATUS_CHANGED",
                "Task " + task.reference() + " changed from " + task.status() + " to " + status + ".", actor, now);
        platform.recordAuditEvent(actor, "Project task " + task.reference() + " changed to " + status
                + " in " + project.reference() + " (entity " + entityId + ")");
        return requireTask(entityId, projectId, taskId);
    }

    @Override
    @Transactional
    public long createMilestone(Actor actor, long entityId, long projectId, String reference, String name,
                               LocalDate dueOn, BigDecimal billingAmount) {
        requireAdministrator(actor);
        LegalEntity entity = platform.legalEntity(actor, entityId);
        lockProject(entityId, projectId);
        Project project = requireProject(entityId, projectId);
        requireActive(project);
        String milestoneReference = reference(reference);
        String milestoneName = text(name, 160, "Milestone name");
        dateRange(dueOn, dueOn, "Milestone");
        if (dueOn.isBefore(project.startsOn()) || dueOn.isAfter(project.endsOn())) {
            throw new IllegalArgumentException("Milestone due date must fit within the inclusive project dates.");
        }
        BigDecimal amount = amount(billingAmount, "Milestone contract amount");
        if (exists("SELECT id FROM projects_milestone WHERE entity_id = ? AND reference = ?",
                entityId, milestoneReference)) {
            throw new IllegalArgumentException("Milestone reference already exists in this legal entity.");
        }
        Instant now = clock.instant();
        long milestoneId = insert("""
                INSERT INTO projects_milestone (entity_id, project_id, reference, name, due_on,
                    billing_amount, currency, status, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'PLANNED', ?, ?)
                """, statement -> {
            statement.setLong(1, entityId);
            statement.setLong(2, projectId);
            statement.setString(3, milestoneReference);
            statement.setString(4, milestoneName);
            statement.setObject(5, dueOn);
            statement.setBigDecimal(6, amount);
            statement.setString(7, entity.currency());
            statement.setString(8, actor.id());
            statement.setObject(9, offset(now));
        });
        addEvent(entityId, projectId, "MILESTONE_ADDED", "Milestone " + milestoneReference + " added.", actor, now);
        platform.recordAuditEvent(actor, "Project milestone " + milestoneReference + " added to "
                + project.reference() + " (entity " + entityId + ")");
        return milestoneId;
    }

    @Override
    @Transactional
    public void linkMilestoneTask(Actor actor, long entityId, long projectId, long milestoneId, long taskId) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        lockProject(entityId, projectId);
        Project project = requireProject(entityId, projectId);
        requireActive(project);
        ProjectMilestone milestone = requireMilestone(entityId, projectId, milestoneId);
        if (milestone.status() != ProjectMilestoneStatus.PLANNED) {
            throw new IllegalStateException("Accepted milestones cannot change their task scope.");
        }
        ProjectTask task = requireTask(entityId, projectId, taskId);
        if (exists("""
                SELECT task_id FROM projects_milestone_task
                WHERE entity_id = ? AND project_id = ? AND milestone_id = ? AND task_id = ?
                """, entityId, projectId, milestoneId, taskId)) {
            return;
        }
        jdbc.update("""
                INSERT INTO projects_milestone_task (entity_id, project_id, milestone_id, task_id)
                VALUES (?, ?, ?, ?)
                """, entityId, projectId, milestoneId, taskId);
        Instant now = clock.instant();
        addEvent(entityId, projectId, "MILESTONE_TASK_LINKED", "Task " + task.reference()
                + " linked to milestone " + milestone.reference() + ".", actor, now);
        platform.recordAuditEvent(actor, "Project task " + task.reference() + " linked to milestone "
                + milestone.reference() + " in " + project.reference() + " (entity " + entityId + ")");
    }

    @Override
    @Transactional(readOnly = true)
    public ProjectPage<ProjectMilestone> searchMilestones(Actor actor, long entityId, long projectId,
                                                           String text, int page, int size) {
        platform.legalEntity(actor, entityId);
        requireProject(entityId, projectId);
        validatePage(text, page, size);
        StringBuilder sql = new StringBuilder(
                "SELECT * FROM projects_milestone WHERE entity_id = ? AND project_id = ?");
        List<Object> parameters = new ArrayList<>();
        parameters.add(entityId);
        parameters.add(projectId);
        String search = text.trim();
        if (!search.isEmpty()) {
            sql.append(" AND (LOWER(reference) LIKE ? ESCAPE '!' OR LOWER(name) LIKE ? ESCAPE '!')");
            String pattern = "%" + escapeLike(search.toLowerCase()) + "%";
            parameters.add(pattern);
            parameters.add(pattern);
        }
        sql.append(" ORDER BY id LIMIT ? OFFSET ?");
        parameters.add(size + 1);
        parameters.add((long) page * size);
        return page(jdbc.query(sql.toString(), MILESTONE_ROW, parameters.toArray()), size);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProjectTask> milestoneTasks(Actor actor, long entityId, long projectId, long milestoneId) {
        platform.legalEntity(actor, entityId);
        requireProject(entityId, projectId);
        requireMilestone(entityId, projectId, milestoneId);
        return jdbc.query("""
                SELECT t.* FROM projects_task t
                JOIN projects_milestone_task mt ON mt.entity_id = t.entity_id
                    AND mt.project_id = t.project_id AND mt.task_id = t.id
                WHERE mt.entity_id = ? AND mt.project_id = ? AND mt.milestone_id = ?
                ORDER BY t.id
                """, TASK_ROW, entityId, projectId, milestoneId);
    }

    @Override
    @Transactional
    public ProjectMilestone acceptMilestone(Actor actor, long entityId, long projectId, long milestoneId,
                                            LocalDate acceptedOn, String acceptanceNote, String idempotencyKey) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        lockProject(entityId, projectId);
        Project project = requireProject(entityId, projectId);
        requireActive(project);
        ProjectMilestone milestone = requireMilestone(entityId, projectId, milestoneId);
        String note = text(acceptanceNote, 500, "Acceptance note");
        String key = idempotencyKey(idempotencyKey);
        if (acceptedOn == null || acceptedOn.isBefore(project.startsOn()) || acceptedOn.isAfter(LocalDate.now(clock))) {
            throw new IllegalArgumentException("Acceptance date must be on or after project start and not in the future.");
        }
        if (milestone.status() == ProjectMilestoneStatus.ACCEPTED) {
            if (milestone.acceptedOn().equals(acceptedOn) && milestone.acceptanceNote().equals(note)
                    && milestone.acceptanceIdempotencyKey().equals(key) && milestone.acceptedBy().equals(actor.id())) {
                return milestone;
            }
            throw new IllegalStateException("Milestone is already accepted with a different request.");
        }
        if (exists("SELECT id FROM projects_milestone WHERE entity_id = ? AND acceptance_idempotency_key = ?",
                entityId, key)) {
            throw new IllegalArgumentException("Milestone acceptance idempotency key is already in use.");
        }
        if (!exists("""
                SELECT task_id FROM projects_milestone_task
                WHERE entity_id = ? AND project_id = ? AND milestone_id = ?
                """, entityId, projectId, milestoneId)) {
            throw new IllegalStateException("A milestone requires at least one linked task before acceptance.");
        }
        if (exists("""
                SELECT mt.task_id FROM projects_milestone_task mt
                JOIN projects_task t ON t.entity_id = mt.entity_id AND t.project_id = mt.project_id
                    AND t.id = mt.task_id
                WHERE mt.entity_id = ? AND mt.project_id = ? AND mt.milestone_id = ? AND t.status <> 'COMPLETE'
                """, entityId, projectId, milestoneId)) {
            throw new IllegalStateException("Every linked task must be complete before milestone acceptance.");
        }
        Instant now = clock.instant();
        jdbc.update("""
                UPDATE projects_milestone SET status = 'ACCEPTED', accepted_on = ?, acceptance_note = ?,
                    accepted_by = ?, acceptance_idempotency_key = ?
                WHERE entity_id = ? AND project_id = ? AND id = ? AND status = 'PLANNED'
                """, acceptedOn, note, actor.id(), key, entityId, projectId, milestoneId);
        jdbc.update("""
                INSERT INTO projects_milestone_task_snapshot (entity_id, project_id, milestone_id, task_id,
                    task_reference, task_name, starts_on, ends_on, planned_hours, task_status)
                SELECT t.entity_id, t.project_id, ?, t.id, t.reference, t.name, t.starts_on, t.ends_on,
                    t.planned_hours, t.status
                FROM projects_task t
                JOIN projects_milestone_task mt ON mt.entity_id = t.entity_id
                    AND mt.project_id = t.project_id AND mt.task_id = t.id
                WHERE mt.entity_id = ? AND mt.project_id = ? AND mt.milestone_id = ?
                """, milestoneId, entityId, projectId, milestoneId);
        addEvent(entityId, projectId, "MILESTONE_ACCEPTED", "Milestone " + milestone.reference()
                + " accepted on " + acceptedOn + ".", actor, now);
        platform.recordAuditEvent(actor, "Project milestone " + milestone.reference() + " accepted for "
                + project.reference() + " (entity " + entityId + ")");
        return requireMilestone(entityId, projectId, milestoneId);
    }

    @Override
    @Transactional
    public ProjectBillingPreview createMilestoneBillingPreview(Actor actor, long entityId, long projectId,
                                                                long milestoneId, String idempotencyKey) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        lockProject(entityId, projectId);
        Project project = requireProject(entityId, projectId);
        ProjectMilestone milestone = requireMilestone(entityId, projectId, milestoneId);
        if (milestone.status() != ProjectMilestoneStatus.ACCEPTED) {
            throw new IllegalStateException("Only accepted milestones are eligible for a billing preview.");
        }
        if (milestone.billingAmount().signum() <= 0) {
            throw new IllegalStateException("A zero-amount milestone is not billable.");
        }
        String key = idempotencyKey(idempotencyKey);
        List<ProjectBillingPreview> byKey = jdbc.query("""
                SELECT * FROM projects_billing_preview WHERE entity_id = ? AND idempotency_key = ?
                """, BILLING_PREVIEW_ROW, entityId, key);
        if (!byKey.isEmpty()) {
            ProjectBillingPreview existing = byKey.getFirst();
            if (existing.projectId() == projectId && existing.milestoneId() == milestoneId) {
                return existing;
            }
            throw new IllegalArgumentException("Billing preview idempotency key belongs to another milestone.");
        }
        if (exists("SELECT id FROM projects_billing_preview WHERE entity_id = ? AND milestone_id = ?",
                entityId, milestoneId)) {
            throw new IllegalStateException("A billing preview already exists for this milestone.");
        }
        Instant now = clock.instant();
        long previewId = insert("""
                INSERT INTO projects_billing_preview (entity_id, project_id, milestone_id, project_reference,
                    customer_account_id, customer_reference, milestone_reference, milestone_name, accepted_by,
                    amount, currency, accepted_on, status, idempotency_key, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PREVIEW', ?, ?, ?)
                """, statement -> {
            statement.setLong(1, entityId);
            statement.setLong(2, projectId);
            statement.setLong(3, milestoneId);
            statement.setString(4, project.reference());
            statement.setLong(5, project.customerAccountId());
            statement.setString(6, project.customerReference());
            statement.setString(7, milestone.reference());
            statement.setString(8, milestone.name());
            statement.setString(9, milestone.acceptedBy());
            statement.setBigDecimal(10, milestone.billingAmount());
            statement.setString(11, milestone.currency());
            statement.setObject(12, milestone.acceptedOn());
            statement.setString(13, key);
            statement.setString(14, actor.id());
            statement.setObject(15, offset(now));
        });
        addEvent(entityId, projectId, "BILLING_PREVIEW_CREATED", "Non-posting billing preview "
                + previewId + " created for milestone " + milestone.reference() + ".", actor, now);
        platform.recordAuditEvent(actor, "Project milestone billing preview " + previewId + " created for "
                + milestone.reference() + " (entity " + entityId + "); no financial posting");
        return requireBillingPreview(entityId, projectId, milestoneId);
    }

    @Override
    @Transactional(readOnly = true)
    public ProjectPage<ProjectBillingPreview> billingPreviews(Actor actor, long entityId, long projectId,
                                                               int page, int size) {
        platform.legalEntity(actor, entityId);
        requireProject(entityId, projectId);
        validatePage("", page, size);
        List<ProjectBillingPreview> results = jdbc.query("""
                SELECT * FROM projects_billing_preview WHERE entity_id = ? AND project_id = ?
                ORDER BY id LIMIT ? OFFSET ?
                """, BILLING_PREVIEW_ROW, entityId, projectId, size + 1, (long) page * size);
        return page(results, size);
    }

    @Override
    @Transactional
    public ProjectCostSnapshot recordApprovedTimeSnapshot(Actor actor, long entityId, long projectId, long taskId,
                                                           ProjectCostSourceKind sourceKind, long timesheetId, long timesheetLineId,
                                                           String timesheetReference, String employeeReference,
                                                           LocalDate serviceDate, BigDecimal hours,
                                                           BigDecimal costAmount, String currency,
                                                           String approvalReference, String approvedBy,
                                                           String idempotencyKey) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        lockProject(entityId, projectId);
        Project project = requireProject(entityId, projectId);
        requireActive(project);
        requireTask(entityId, projectId, taskId);
        requireSourceKind(sourceKind, ProjectCostSourceKind.TIME_ENTRY);
        String person = reference(employeeReference);
        BigDecimal exactHours = hours(hours);
        BigDecimal cost = amount(costAmount, "Approved time cost");
        return writeCostSnapshot(actor, project, taskId, ProjectCostSnapshotType.TIME, sourceKind, timesheetId,
                timesheetLineId, text(timesheetReference, 80, "Timesheet reference"), person,
                serviceDate, exactHours, cost, currency, null, approvalReference, approvedBy, idempotencyKey);
    }

    @Override
    @Transactional
    public ProjectCostSnapshot recordApprovedExpenseSnapshot(Actor actor, long entityId, long projectId,
                                                              Long taskId, ProjectCostSourceKind sourceKind,
                                                              long claimId, long claimLineId,
                                                              String claimReference, String expenseCategory,
                                                              LocalDate incurredOn, BigDecimal amount,
                                                              String currency, String approvalReference,
                                                              String approvedBy, String idempotencyKey) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        lockProject(entityId, projectId);
        Project project = requireProject(entityId, projectId);
        requireActive(project);
        if (taskId != null) {
            requireTask(entityId, projectId, taskId);
        }
        requireSourceKind(sourceKind, ProjectCostSourceKind.EXPENSE_CLAIM);
        BigDecimal cost = amount(amount, "Approved expense amount");
        return writeCostSnapshot(actor, project, taskId, ProjectCostSnapshotType.EXPENSE, sourceKind, claimId,
                claimLineId, text(claimReference, 80, "Expense claim reference"), null,
                incurredOn, null, cost, currency, null, approvalReference, approvedBy, idempotencyKey,
                text(expenseCategory, 160, "Expense category"));
    }

    @Override
    @Transactional
    public ProjectCostSnapshot recordApprovedCostCorrection(Actor actor, long entityId, long projectId,
                                                             long originalSnapshotId, long correctionDocumentId,
                                                             long correctionLineId, String correctionReference,
                                                             String approvalReference, String approvedBy,
                                                             BigDecimal negativeHours, BigDecimal negativeAmount,
                                                             String idempotencyKey) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        lockProject(entityId, projectId);
        Project project = requireProject(entityId, projectId);
        requireActive(project);
        ProjectCostSnapshot original = requireCostSnapshot(entityId, projectId, originalSnapshotId);
        if (original.type() == ProjectCostSnapshotType.CORRECTION) {
            throw new IllegalArgumentException("A correction must reference an original time or expense snapshot.");
        }
        if (negativeAmount == null || negativeAmount.signum() >= 0) {
            throw new IllegalArgumentException("Correction amount must be negative.");
        }
        BigDecimal signedAmount = exactScale(negativeAmount, 2, 19, "Correction amount");
        BigDecimal signedHours = null;
        if (original.quantity() != null) {
            if (negativeHours == null || negativeHours.signum() >= 0) {
                throw new IllegalArgumentException("Time correction hours must be negative.");
            }
            signedHours = exactScale(negativeHours, 2, 9, "Correction hours");
        } else if (negativeHours != null && negativeHours.signum() != 0) {
            throw new IllegalArgumentException("Expense corrections cannot include hours.");
        }
        String correctionKey = idempotencyKey(idempotencyKey);
        String correctionSource = text(correctionReference, 80, "Correction reference");
        String approval = text(approvalReference, 80, "Source approval reference");
        String approver = reference(approvedBy);
        String description = "Approved correction of " + original.sourceReference();
        List<ProjectCostSnapshot> byKey = jdbc.query("""
                SELECT * FROM projects_cost_snapshot WHERE entity_id = ? AND idempotency_key = ?
                """, COST_SNAPSHOT_ROW, entityId, correctionKey);
        if (!byKey.isEmpty()) {
            ProjectCostSnapshot existing = byKey.getFirst();
            if (sameCostPayload(existing, projectId, original.taskId(), ProjectCostSnapshotType.CORRECTION,
                    ProjectCostSourceKind.CORRECTION, correctionDocumentId, correctionLineId, correctionSource, original.resourceReference(),
                    description, original.serviceDate(), signedHours, signedAmount, original.currency(),
                    original.id(), approval, approver)) {
                return existing;
            }
            throw new IllegalArgumentException("Cost correction idempotency key was reused with a different payload.");
        }
        BigDecimal previousAmount = jdbc.queryForObject("""
                SELECT COALESCE(SUM(amount), CAST(0 AS DECIMAL(19, 2)))
                FROM projects_cost_snapshot WHERE entity_id = ? AND project_id = ? AND corrects_snapshot_id = ?
                """, BigDecimal.class, entityId, projectId, originalSnapshotId);
        if (original.amount().add(previousAmount).add(signedAmount).signum() < 0) {
            throw new IllegalArgumentException("Corrections cannot reverse more cost than the original snapshot.");
        }
        if (signedHours != null) {
            BigDecimal previousHours = jdbc.queryForObject("""
                    SELECT COALESCE(SUM(quantity), CAST(0 AS DECIMAL(9, 2)))
                    FROM projects_cost_snapshot WHERE entity_id = ? AND project_id = ? AND corrects_snapshot_id = ?
                    """, BigDecimal.class, entityId, projectId, originalSnapshotId);
            if (original.quantity().add(previousHours).add(signedHours).signum() < 0) {
                throw new IllegalArgumentException("Corrections cannot reverse more hours than the original snapshot.");
            }
        }
        return writeCostSnapshot(actor, project, original.taskId(), ProjectCostSnapshotType.CORRECTION,
                ProjectCostSourceKind.CORRECTION, correctionDocumentId, correctionLineId, correctionSource,
                original.resourceReference(), original.serviceDate(), signedHours, signedAmount,
                original.currency(), original.id(), approval, approver, correctionKey, description);
    }

    @Override
    @Transactional(readOnly = true)
    public ProjectPage<ProjectCostSnapshot> searchCostSnapshots(Actor actor, long entityId, long projectId,
                                                                int page, int size) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        requireProject(entityId, projectId);
        validatePage("", page, size);
        List<ProjectCostSnapshot> results = jdbc.query("""
                SELECT * FROM projects_cost_snapshot WHERE entity_id = ? AND project_id = ?
                ORDER BY id LIMIT ? OFFSET ?
                """, COST_SNAPSHOT_ROW, entityId, projectId, size + 1, (long) page * size);
        return page(results, size);
    }

    @Override
    @Transactional(readOnly = true)
    public ProjectCostSummary costSummary(Actor actor, long entityId, long projectId) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        Project project = requireProject(entityId, projectId);
        BigDecimal actualCost = jdbc.queryForObject("""
                SELECT COALESCE(SUM(amount), CAST(0 AS DECIMAL(19, 2)))
                FROM projects_cost_snapshot WHERE entity_id = ? AND project_id = ?
                """, BigDecimal.class, entityId, projectId);
        BigDecimal acceptedAmount = jdbc.queryForObject("""
                SELECT COALESCE(SUM(billing_amount), CAST(0 AS DECIMAL(19, 2)))
                FROM projects_milestone WHERE entity_id = ? AND project_id = ? AND status = 'ACCEPTED'
                """, BigDecimal.class, entityId, projectId);
        Long snapshotCount = jdbc.queryForObject("""
                SELECT COUNT(*) FROM projects_cost_snapshot WHERE entity_id = ? AND project_id = ?
                """, Long.class, entityId, projectId);
        return new ProjectCostSummary(project.budgetAmount(), actualCost,
                actualCost.subtract(project.budgetAmount()), project.budgetAmount().subtract(actualCost),
                acceptedAmount, acceptedAmount.subtract(actualCost), snapshotCount, project.currency());
    }

    private ProjectCostSnapshot writeCostSnapshot(Actor actor, Project project, Long taskId,
                                                   ProjectCostSnapshotType type, ProjectCostSourceKind sourceKind,
                                                   long sourceDocumentId,
                                                   long sourceLineId, String sourceReference,
                                                   String resourceReference, LocalDate serviceDate,
                                                   BigDecimal quantity, BigDecimal amount, String currency,
                                                   Long correctsSnapshotId, String approvalReference,
                                                   String approvedBy, String idempotencyKey) {
        return writeCostSnapshot(actor, project, taskId, type, sourceKind, sourceDocumentId, sourceLineId,
                sourceReference, resourceReference, serviceDate, quantity, amount, currency, correctsSnapshotId,
                approvalReference, approvedBy, idempotencyKey,
                type == ProjectCostSnapshotType.TIME ? "Approved Workforce time" : "Approved Workforce expense");
    }

    private ProjectCostSnapshot writeCostSnapshot(Actor actor, Project project, Long taskId,
                                                   ProjectCostSnapshotType type, ProjectCostSourceKind sourceKind,
                                                   long sourceDocumentId,
                                                   long sourceLineId, String sourceReference,
                                                   String resourceReference, LocalDate serviceDate,
                                                   BigDecimal quantity, BigDecimal amount, String currency,
                                                   Long correctsSnapshotId, String approvalReference,
                                                   String approvedBy, String idempotencyKey, String description) {
        if (sourceDocumentId < 1 || sourceLineId < 1) {
            throw new IllegalArgumentException("Workforce source document and line IDs must be positive.");
        }
        if (serviceDate == null || serviceDate.isBefore(project.startsOn()) || serviceDate.isAfter(project.endsOn())) {
            throw new IllegalArgumentException("Cost service date must fit within inclusive project dates.");
        }
        if (currency == null || !currency.equals(project.currency())) {
            throw new IllegalArgumentException("Cost snapshot currency must match the project entity currency.");
        }
        if (quantity != null) {
            exactScale(quantity, 2, 9, "Snapshot quantity");
        }
        String key = idempotencyKey(idempotencyKey);
        String approval = text(approvalReference, 80, "Source approval reference");
        String approver = reference(approvedBy);
        List<ProjectCostSnapshot> byKey = jdbc.query("""
                SELECT * FROM projects_cost_snapshot WHERE entity_id = ? AND idempotency_key = ?
                """, COST_SNAPSHOT_ROW, project.entityId(), key);
        if (!byKey.isEmpty()) {
            ProjectCostSnapshot existing = byKey.getFirst();
            if (sameCostPayload(existing, project.id(), taskId, type, sourceKind, sourceDocumentId, sourceLineId,
                    sourceReference, resourceReference, description, serviceDate, quantity, amount, currency,
                    correctsSnapshotId, approval, approver)) {
                return existing;
            }
            throw new IllegalArgumentException("Cost snapshot idempotency key was reused with a different payload.");
        }
        if (exists("""
                SELECT id FROM projects_cost_snapshot
                WHERE entity_id = ? AND source_module = 'WORKFORCE' AND source_kind = ?
                    AND source_document_id = ? AND source_line_id = ?
                """, project.entityId(), sourceKind.name(), sourceDocumentId, sourceLineId)) {
            throw new IllegalArgumentException("Workforce source line already has a project cost snapshot.");
        }
        Instant now = clock.instant();
        long snapshotId = insert("""
                INSERT INTO projects_cost_snapshot (entity_id, project_id, task_id, cost_type, source_module,
                    source_kind, source_document_id, source_line_id, source_reference, resource_reference, description,
                    service_date, quantity, amount, currency, corrects_snapshot_id, approval_reference,
                    approved_by, idempotency_key, created_by, created_at)
                VALUES (?, ?, ?, ?, 'WORKFORCE', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, statement -> {
            statement.setLong(1, project.entityId());
            statement.setLong(2, project.id());
            if (taskId == null) {
                statement.setNull(3, java.sql.Types.BIGINT);
            } else {
                statement.setLong(3, taskId);
            }
            statement.setString(4, type.name());
            statement.setString(5, sourceKind.name());
            statement.setLong(6, sourceDocumentId);
            statement.setLong(7, sourceLineId);
            statement.setString(8, text(sourceReference, 80, "Source reference"));
            statement.setString(9, resourceReference);
            statement.setString(10, description);
            statement.setObject(11, serviceDate);
            if (quantity == null) {
                statement.setNull(12, java.sql.Types.DECIMAL);
            } else {
                statement.setBigDecimal(12, quantity);
            }
            statement.setBigDecimal(13, amount);
            statement.setString(14, currency);
            if (correctsSnapshotId == null) {
                statement.setNull(15, java.sql.Types.BIGINT);
            } else {
                statement.setLong(15, correctsSnapshotId);
            }
            statement.setString(16, approval);
            statement.setString(17, approver);
            statement.setString(18, key);
            statement.setString(19, actor.id());
            statement.setObject(20, offset(now));
        });
        addEvent(project.entityId(), project.id(), "COST_SNAPSHOT_RECORDED",
                type + " cost snapshot " + snapshotId + " recorded from Workforce.", actor, now);
        platform.recordAuditEvent(actor, "Project cost snapshot " + snapshotId + " recorded for "
                + project.reference() + " (entity " + project.entityId() + "); source remains in Workforce");
        return requireCostSnapshot(project.entityId(), project.id(), snapshotId);
    }

    private boolean sameCostPayload(ProjectCostSnapshot existing, long projectId, Long taskId,
                                    ProjectCostSnapshotType type, ProjectCostSourceKind sourceKind,
                                    long sourceDocumentId, long sourceLineId, String sourceReference, String resourceReference, String description,
                                    LocalDate serviceDate, BigDecimal quantity, BigDecimal amount, String currency,
                                    Long correctsSnapshotId, String approvalReference, String approvedBy) {
        return existing.projectId() == projectId && java.util.Objects.equals(existing.taskId(), taskId)
                && existing.type() == type && existing.sourceKind() == sourceKind
                && existing.sourceDocumentId() == sourceDocumentId
                && existing.sourceLineId() == sourceLineId && existing.sourceReference().equals(sourceReference)
                && java.util.Objects.equals(existing.resourceReference(), resourceReference)
                && existing.description().equals(description) && existing.serviceDate().equals(serviceDate)
                && java.util.Objects.equals(existing.quantity(), quantity)
                && existing.amount().compareTo(amount) == 0 && existing.currency().equals(currency)
                && java.util.Objects.equals(existing.correctsSnapshotId(), correctsSnapshotId)
                && existing.approvalReference().equals(approvalReference)
                && existing.approvedBy().equals(approvedBy);
    }

    private void requireSourceKind(ProjectCostSourceKind actual, ProjectCostSourceKind expected) {
        if (actual != expected) {
            throw new IllegalArgumentException("Source kind must be " + expected + " for this snapshot command.");
        }
    }

    private Project requireProject(long entityId, long projectId) {
        List<Project> rows = jdbc.query("SELECT * FROM projects_project WHERE entity_id = ? AND id = ?",
                PROJECT_ROW, entityId, projectId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Project does not exist in the selected legal entity.");
        }
        return rows.getFirst();
    }

    private ProjectTask requireTask(long entityId, long projectId, long taskId) {
        List<ProjectTask> rows = jdbc.query("""
                SELECT * FROM projects_task WHERE entity_id = ? AND project_id = ? AND id = ?
                """, TASK_ROW, entityId, projectId, taskId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Task does not exist in the selected project and legal entity.");
        }
        return rows.getFirst();
    }

    private ProjectMilestone requireMilestone(long entityId, long projectId, long milestoneId) {
        List<ProjectMilestone> rows = jdbc.query("""
                SELECT * FROM projects_milestone WHERE entity_id = ? AND project_id = ? AND id = ?
                """, MILESTONE_ROW, entityId, projectId, milestoneId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Milestone does not exist in the selected project and legal entity.");
        }
        return rows.getFirst();
    }

    private ProjectBillingPreview requireBillingPreview(long entityId, long projectId, long milestoneId) {
        List<ProjectBillingPreview> rows = jdbc.query("""
                SELECT * FROM projects_billing_preview WHERE entity_id = ? AND project_id = ? AND milestone_id = ?
                """, BILLING_PREVIEW_ROW, entityId, projectId, milestoneId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Billing preview does not exist in the selected project and entity.");
        }
        return rows.getFirst();
    }

    private ProjectCostSnapshot requireCostSnapshot(long entityId, long projectId, long snapshotId) {
        List<ProjectCostSnapshot> rows = jdbc.query("""
                SELECT * FROM projects_cost_snapshot WHERE entity_id = ? AND project_id = ? AND id = ?
                """, COST_SNAPSHOT_ROW, entityId, projectId, snapshotId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Cost snapshot does not exist in the selected project and entity.");
        }
        return rows.getFirst();
    }

    private ProjectResourceAllocation resourceAllocationForIdempotency(long entityId, String key) {
        List<ProjectResourceAllocation> rows = jdbc.query("""
                SELECT * FROM projects_resource_allocation WHERE entity_id = ? AND idempotency_key = ?
                """, RESOURCE_ALLOCATION_ROW, entityId, key);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private ProjectChangeRequest changeRequestForIdempotency(long entityId, String key) {
        List<ProjectChangeRequest> rows = jdbc.query("""
                SELECT * FROM projects_change_request WHERE entity_id = ? AND idempotency_key = ?
                """, CHANGE_REQUEST_ROW, entityId, key);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private ProjectChangeRequest requireChangeRequest(long entityId, long projectId, long requestId) {
        List<ProjectChangeRequest> rows = jdbc.query("""
                SELECT * FROM projects_change_request WHERE entity_id = ? AND project_id = ? AND id = ?
                """, CHANGE_REQUEST_ROW, entityId, projectId, requestId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Change request does not exist in the selected project and entity.");
        }
        return rows.getFirst();
    }

    private Project projectForIdempotency(long entityId, String key) {
        List<Project> rows = jdbc.query("""
                SELECT * FROM projects_project WHERE entity_id = ? AND idempotency_key = ?
                """, PROJECT_ROW, entityId, key);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private boolean hasPath(long entityId, long projectId, long start, long target) {
        ArrayDeque<Long> pending = new ArrayDeque<>();
        Set<Long> visited = new HashSet<>();
        pending.add(start);
        while (!pending.isEmpty()) {
            long current = pending.removeFirst();
            if (current == target) {
                return true;
            }
            if (visited.add(current)) {
                List<Long> successors = jdbc.queryForList("""
                        SELECT successor_task_id FROM projects_task_dependency
                        WHERE entity_id = ? AND project_id = ? AND predecessor_task_id = ?
                        """, Long.class, entityId, projectId, current);
                pending.addAll(successors);
            }
        }
        return false;
    }

    private void lockProject(long entityId, long projectId) {
        List<Long> ids = jdbc.queryForList("""
                SELECT id FROM projects_project WHERE entity_id = ? AND id = ? FOR UPDATE
                """, Long.class, entityId, projectId);
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("Project does not exist in the selected legal entity.");
        }
    }

    private void requireActive(Project project) {
        if (project.status() != ProjectStatus.ACTIVE) {
            throw new IllegalStateException("Only active projects accept schedule changes.");
        }
    }

    private void addEvent(long entityId, long projectId, String type, String description, Actor actor, Instant now) {
        jdbc.update("""
                INSERT INTO projects_history (entity_id, project_id, event_type, description, actor_id, occurred_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """, entityId, projectId, type, description, actor.id(), offset(now));
    }

    private long insert(String sql, StatementBinder binder) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            binder.bind(statement);
            return statement;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("Database did not return a generated identifier.");
        }
        return key.longValue();
    }

    private boolean exists(String sql, Object... parameters) {
        return !jdbc.queryForList(sql, Long.class, parameters).isEmpty();
    }

    private static <T> ProjectPage<T> page(List<T> results, int size) {
        boolean hasNext = results.size() > size;
        return new ProjectPage<>(hasNext ? results.subList(0, size) : results, hasNext);
    }

    private static void validatePage(String text, int page, int size) {
        if (text == null || text.length() > 100 || page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Search text, page or page size is invalid.");
        }
    }

    private static String escapeLike(String text) {
        return text.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    private static String reference(String value) {
        if (value == null || !value.matches("[A-Z0-9][A-Z0-9_-]{0,39}")) {
            throw new IllegalArgumentException("Reference must be uppercase letters, digits, '_' or '-'.");
        }
        return value;
    }

    private static String text(String value, int max, String field) {
        if (value == null || value.trim().isEmpty() || value.trim().length() > max) {
            throw new IllegalArgumentException(field + " must contain 1 to " + max + " characters.");
        }
        return value.trim();
    }

    private static String idempotencyKey(String value) {
        if (value == null || !value.matches("[A-Za-z0-9][A-Za-z0-9._:-]{0,99}")) {
            throw new IllegalArgumentException("Idempotency key must contain 1 to 100 supported characters.");
        }
        return value;
    }

    private static void dateRange(LocalDate startsOn, LocalDate endsOn, String label) {
        if (startsOn == null || endsOn == null || endsOn.isBefore(startsOn)) {
            throw new IllegalArgumentException(label + " end date must be on or after its start date.");
        }
    }

    private static BigDecimal amount(BigDecimal value, String label) {
        if (value == null || value.signum() < 0) {
            throw new IllegalArgumentException(label + " must be nonnegative.");
        }
        return exactScale(value, 2, 19, label);
    }

    private static BigDecimal signedAmount(BigDecimal value, String label) {
        if (value == null) {
            throw new IllegalArgumentException(label + " is required.");
        }
        return exactScale(value, 2, 19, label);
    }

    private static BigDecimal hours(BigDecimal value) {
        if (value == null || value.signum() <= 0) {
            throw new IllegalArgumentException("Planned hours must be positive.");
        }
        return exactScale(value, 2, 9, "Planned hours");
    }

    private static BigDecimal exactScale(BigDecimal value, int scale, int precision, String label) {
        try {
            BigDecimal scaled = value.setScale(scale, RoundingMode.UNNECESSARY);
            if (scaled.precision() > precision) {
                throw new IllegalArgumentException(label + " exceeds the supported precision.");
            }
            return scaled;
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException(label + " supports at most " + scale + " decimal places.", ex);
        }
    }

    private static OffsetDateTime offset(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    private static void requireAdministrator(Actor actor) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Administrator access is required for project changes.");
        }
    }

    @FunctionalInterface
    private interface StatementBinder {
        void bind(PreparedStatement statement) throws java.sql.SQLException;
    }
}
