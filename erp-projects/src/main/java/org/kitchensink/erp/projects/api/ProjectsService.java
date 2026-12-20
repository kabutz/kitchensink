// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.projects.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.kitchensink.erp.foundation.api.Actor;

/** Public entity-scoped project, schedule, milestone and non-posting cost commands and queries. */
public interface ProjectsService {
    /**
     * Creates an active project using a CRM customer snapshot and the entity's functional currency.
     * Replaying the same entity-scoped key and exact payload returns the original ID.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param reference uppercase stable project reference
     * @param name display name
     * @param customerAccountId same-entity unmerged CRM customer account
     * @param startsOn inclusive project start
     * @param endsOn inclusive project end
     * @param budgetAmount nonnegative amount, exactly representable to two decimals
     * @param idempotencyKey stable client key, at most 100 characters
     * @return existing or newly created project ID
     * @throws IllegalArgumentException for invalid input, missing customer or conflicting replay
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    long createProject(Actor actor, long entityId, String reference, String name, long customerAccountId,
                       LocalDate startsOn, LocalDate endsOn, BigDecimal budgetAmount, String idempotencyKey);

    /**
     * Reads one project and rejects a project outside the supplied entity.
     * @param actor caller with selected-entity access
     * @param entityId owning legal entity
     * @param projectId project to read
     * @return the scoped project
     */
    Project project(Actor actor, long entityId, long projectId);

    /**
     * Searches by literal project reference/name, ordered by stable ID.
     * @param actor caller with selected-entity access
     * @param entityId owning legal entity
     * @param text literal reference/name search text
     * @param status optional exact status filter; null includes every supported status
     * @param page zero-based page, 0–1000
     * @param size page size, 1–100
     * @return bounded result page
     */
    ProjectPage<Project> searchProjects(Actor actor, long entityId, String text,
                                        ProjectStatus status, int page, int size);

    /**
     * Adds a planned task. Task dates must fit the project and any parent task.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param projectId active project
     * @param reference entity-unique uppercase reference
     * @param name display name
     * @param parentTaskId optional task in this same project
     * @param startsOn inclusive start date
     * @param endsOn inclusive end date
     * @param plannedHours positive exact decimal hours, at most two decimal places
     * @return generated task ID
     * @throws IllegalArgumentException for invalid values or references
     * @throws IllegalStateException when the project is not active
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    long addTask(Actor actor, long entityId, long projectId, String reference, String name,
                 Long parentTaskId, LocalDate startsOn, LocalDate endsOn, BigDecimal plannedHours);

    /**
     * Searches tasks by literal reference/name, ordered by ID, after validating project ownership.
     * @param actor caller with selected-entity access
     * @param entityId owning legal entity
     * @param projectId owning project
     * @param text literal reference/name search text
     * @param page zero-based page
     * @param size page size, 1–100
     * @return bounded result page
     */
    ProjectPage<ProjectTask> searchTasks(Actor actor, long entityId, long projectId,
                                         String text, int page, int size);

    /**
     * Adds an immutable planning assignment to a same-project task. The total assigned hours may not
     * exceed the task estimate, and the assignment dates must fit the task schedule. Resource references
     * are opaque external identifiers and are not validated against Workforce.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param projectId owning project
     * @param taskId assigned task
     * @param reference entity-unique allocation reference
     * @param resourceReference opaque employee/team reference supplied by the caller
     * @param startsOn inclusive assignment start within task dates
     * @param endsOn inclusive assignment end within task dates
     * @param allocatedHours positive exact decimal hours
     * @param idempotencyKey stable entity-scoped replay key
     * @return existing or newly created allocation ID
     * @throws IllegalArgumentException for invalid scope, dates, precision, payload replay or task capacity
     * @throws IllegalStateException when the project is inactive or task is complete
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    long createResourceAllocation(Actor actor, long entityId, long projectId, long taskId,
                                  String reference, String resourceReference, LocalDate startsOn,
                                  LocalDate endsOn, BigDecimal allocatedHours, String idempotencyKey);

    /**
     * Searches immutable task allocations by literal allocation, resource or task reference/name.
     * @param actor caller with selected-entity access
     * @param entityId owning legal entity
     * @param projectId owning project
     * @param text literal search text
     * @param page zero-based page
     * @param size page size, 1–100
     * @return bounded result page in stable ID order
     */
    ProjectPage<ProjectResourceAllocation> searchResourceAllocations(Actor actor, long entityId, long projectId,
                                                                      String text, int page, int size);

    /**
     * Submits an immutable request to apply an exact budget delta in the project currency and extend (or retain)
     * the project end date. The request snapshots baseline and current values; only approval updates current values.
     * Project-scoped locking permits one pending request. Exact submission retries return their original
     * request with its current decision even after later approvals; conflicting payloads never change
     * its captured budget and schedule values.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param projectId active project
     * @param reference entity-unique request reference
     * @param reason nonblank explanation
     * @param budgetDelta signed exact two-decimal budget adjustment
     * @param requestedEndsOn requested inclusive end date, not earlier than current project end
     * @param idempotencyKey stable entity-scoped submission replay key
     * @return existing or newly submitted request
     * @throws IllegalArgumentException for invalid values, precision, or conflicting replay
     * @throws IllegalStateException if another request is submitted or the resulting budget is negative
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    ProjectChangeRequest submitChangeRequest(Actor actor, long entityId, long projectId,
                                             String reference, String reason, BigDecimal budgetDelta,
                                             LocalDate requestedEndsOn, String idempotencyKey);

    /**
     * Approves or rejects a submitted request. Approval applies the captured adjustment atomically and
     * verifies the project values have not changed since submission. The original baseline is never
     * replaced, including when a reduction brings the current budget to zero. Concurrent exact decision
     * retries apply the adjustment once. Request, project, history and audit commit or roll back together.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param projectId owning project
     * @param changeRequestId request to resolve
     * @param approve true to approve, false to reject
     * @param resolutionNote recorded decision rationale
     * @param idempotencyKey stable entity-scoped decision replay key
     * @return resolved request, or its prior result for an exact retry
     * @throws IllegalStateException when the request is resolved or the captured project values are stale
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    ProjectChangeRequest resolveChangeRequest(Actor actor, long entityId, long projectId, long changeRequestId,
                                              boolean approve, String resolutionNote, String idempotencyKey);

    /**
     * Searches change requests by literal reference/reason in stable ID order.
     * @param actor caller with selected-entity access
     * @param entityId owning legal entity
     * @param projectId owning project
     * @param text literal search text
     * @param page zero-based page
     * @param size page size, 1–100
     * @return bounded result page
     */
    ProjectPage<ProjectChangeRequest> searchChangeRequests(Actor actor, long entityId, long projectId,
                                                           String text, int page, int size);

    /**
     * Adds an idempotent predecessor-to-successor edge, rejecting self-links and cycles.
     * The predecessor end date must be strictly before the successor start date (inclusive task dates).
     * New edges require both tasks to be planned. Exact duplicates return the stored edge even after
     * work starts; concurrent duplicates create one edge, history event and audit record.
     * A late audit failure rolls back the edge and history, permitting a clean retry.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param projectId active project
     * @param predecessorTaskId prerequisite task
     * @param successorTaskId dependent task
     * @return existing or newly created dependency ID
     * @throws IllegalArgumentException for missing or cross-project tasks
     * @throws IllegalStateException for a self-link, cycle, or reversed schedule
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    long addTaskDependency(Actor actor, long entityId, long projectId,
                           long predecessorTaskId, long successorTaskId);

    /**
     * Reads dependencies in stable predecessor/successor order after validating project ownership.
     * @param actor caller with selected-entity access
     * @param entityId owning legal entity
     * @param projectId owning project
     * @return immutable dependency rows in stable order
     */
    List<ProjectTaskDependency> taskDependencies(Actor actor, long entityId, long projectId);

    /**
     * Changes a task through PLANNED -> IN_PROGRESS -> COMPLETE, enforcing predecessor and child completion.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param projectId active project
     * @param taskId task to transition
     * @param status requested next state
     * @return updated task
     * @throws IllegalStateException for an invalid transition or incomplete prerequisite/child
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    ProjectTask changeTaskStatus(Actor actor, long entityId, long projectId, long taskId, ProjectTaskStatus status);

    /**
     * Creates a planned milestone with a fixed, exact amount in the project's entity currency.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param projectId active project
     * @param reference entity-unique uppercase milestone reference
     * @param name display name
     * @param dueOn inclusive date within project dates
     * @param billingAmount nonnegative exact two-decimal fixed amount
     * @return new milestone ID
     * @throws IllegalArgumentException for invalid values, dates or duplicate reference
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    long createMilestone(Actor actor, long entityId, long projectId, String reference, String name,
                         LocalDate dueOn, BigDecimal billingAmount);

    /**
     * Links a task in the same project to a planned milestone; exact duplicate links are idempotent.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param projectId active project
     * @param milestoneId planned milestone
     * @param taskId same-project task
     * @throws IllegalArgumentException for missing or cross-project identifiers
     * @throws IllegalStateException when the milestone is already accepted
     */
    void linkMilestoneTask(Actor actor, long entityId, long projectId, long milestoneId, long taskId);

    /**
     * Searches milestones by literal reference/name in stable ID order.
     * @param actor caller with selected-entity access
     * @param entityId owning legal entity
     * @param projectId owning project
     * @param text literal reference/name search text
     * @param page zero-based page
     * @param size page size, 1–100
     * @return bounded result page
     */
    ProjectPage<ProjectMilestone> searchMilestones(Actor actor, long entityId, long projectId,
                                                    String text, int page, int size);

    /**
     * Reads linked task snapshots in stable ID order.
     * @param actor caller with selected-entity access
     * @param entityId owning legal entity
     * @param projectId owning project
     * @param milestoneId scoped milestone
     * @return linked tasks in stable order
     */
    List<ProjectTask> milestoneTasks(Actor actor, long entityId, long projectId, long milestoneId);

    /**
     * Accepts a milestone after every linked task is complete; exact replay uses the same key and payload.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param projectId active project
     * @param milestoneId milestone to accept
     * @param acceptedOn effective, non-future acceptance date
     * @param acceptanceNote recorded acceptance rationale
     * @param idempotencyKey stable acceptance replay key
     * @return accepted milestone snapshot
     * @throws IllegalArgumentException for invalid date, note or key
     * @throws IllegalStateException when tasks are incomplete or a different request already accepted it
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    ProjectMilestone acceptMilestone(Actor actor, long entityId, long projectId, long milestoneId,
                                     LocalDate acceptedOn, String acceptanceNote, String idempotencyKey);

    /**
     * Captures one non-posting eligibility snapshot for an accepted, positive-amount milestone.
     * An exact retry with the same entity, project, milestone and key returns the stored snapshot. Reusing the key
     * for another milestone or requesting a second preview for the same milestone is rejected. This never creates
     * an invoice, receivable, journal or payment.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param projectId active project
     * @param milestoneId accepted milestone
     * @param idempotencyKey stable preview replay key scoped to the entity
     * @return existing or newly created PREVIEW-only snapshot
     * @throws IllegalArgumentException when the key is invalid or belongs to another milestone
     * @throws IllegalStateException when the milestone is not accepted, has no positive amount, or already has
     *                               a preview
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    ProjectBillingPreview createMilestoneBillingPreview(Actor actor, long entityId, long projectId,
                                                         long milestoneId, String idempotencyKey);

    /**
     * Lists immutable billing eligibility snapshots in stable ID order.
     * @param actor caller with selected-entity access
     * @param entityId owning legal entity
     * @param projectId owning project
     * @param page zero-based page
     * @param size page size, 1–100
     * @return bounded result page
     */
    ProjectPage<ProjectBillingPreview> billingPreviews(Actor actor, long entityId, long projectId,
                                                        int page, int size);

    /**
     * Imports a Workforce-approved timesheet line as a cost snapshot; Workforce retains timesheet ownership.
     * @param actor authorized integration administrator
     * @param entityId owning legal entity
     * @param projectId active project
     * @param taskId project task for the approved work
     * @param sourceKind must be {@link ProjectCostSourceKind#TIME_ENTRY}; part of the durable source identity
     * @param timesheetId Workforce source timesheet ID
     * @param timesheetLineId Workforce source line ID
     * @param timesheetReference stable Workforce timesheet reference
     * @param employeeReference fictional employee reference, not a person name
     * @param serviceDate date worked, within project dates
     * @param hours positive exact decimal hours at scale 2
     * @param costAmount nonnegative exact cost at scale 2
     * @param currency project functional currency; no conversion is performed
     * @param approvalReference durable Workforce approval reference
     * @param approvedBy Workforce approver reference
     * @param idempotencyKey stable source import replay key
     * @return existing or newly recorded immutable snapshot
     * @throws IllegalArgumentException for conflicting source, precision or currency
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    ProjectCostSnapshot recordApprovedTimeSnapshot(Actor actor, long entityId, long projectId, long taskId,
                                                    ProjectCostSourceKind sourceKind, long timesheetId, long timesheetLineId,
                                                    String timesheetReference, String employeeReference,
                                                    LocalDate serviceDate, BigDecimal hours, BigDecimal costAmount,
                                                    String currency, String approvalReference, String approvedBy,
                                                    String idempotencyKey);

    /**
     * Imports a Workforce-approved expense line as a cost snapshot; it does not create an expense claim.
     * @param actor authorized integration administrator
     * @param entityId owning legal entity
     * @param projectId active project
     * @param taskId optional same-project task allocation
     * @param sourceKind must be {@link ProjectCostSourceKind#EXPENSE_CLAIM}; part of the durable source identity
     * @param claimId Workforce source expense-claim ID
     * @param claimLineId Workforce source expense-line ID
     * @param claimReference stable Workforce claim reference
     * @param expenseCategory fictional expense category
     * @param incurredOn date incurred, within project dates
     * @param amount nonnegative exact cost at scale 2
     * @param currency project functional currency; no conversion is performed
     * @param approvalReference durable Workforce approval reference
     * @param approvedBy Workforce approver reference
     * @param idempotencyKey stable source import replay key
     * @return existing or newly recorded immutable snapshot
     * @throws IllegalArgumentException for conflicting source, precision or currency
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    ProjectCostSnapshot recordApprovedExpenseSnapshot(Actor actor, long entityId, long projectId, Long taskId,
                                                       ProjectCostSourceKind sourceKind, long claimId, long claimLineId, String claimReference,
                                                       String expenseCategory, LocalDate incurredOn,
                                                       BigDecimal amount, String currency,
                                                       String approvalReference, String approvedBy,
                                                       String idempotencyKey);

    /**
     * Imports an approved signed correction that reverses part or all of one source snapshot.
     * @param actor authorized integration administrator
     * @param entityId owning legal entity
     * @param projectId active project
     * @param originalSnapshotId original time/expense snapshot
     * @param correctionDocumentId Workforce correction document ID
     * @param correctionLineId Workforce correction line ID
     * @param correctionReference stable Workforce correction reference
     * @param approvalReference durable Workforce correction approval reference
     * @param approvedBy Workforce approver reference
     * @param negativeHours negative exact hours for time, or zero for expense correction
     * @param negativeAmount negative exact cost correction at scale 2
     * @param idempotencyKey stable correction replay key
     * @return existing or newly recorded correction snapshot with source kind {@link ProjectCostSourceKind#CORRECTION}
     * @throws IllegalArgumentException for cross-project references or over-correction
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    ProjectCostSnapshot recordApprovedCostCorrection(Actor actor, long entityId, long projectId,
                                                      long originalSnapshotId, long correctionDocumentId,
                                                      long correctionLineId, String correctionReference,
                                                      String approvalReference, String approvedBy,
                                                      BigDecimal negativeHours, BigDecimal negativeAmount,
                                                      String idempotencyKey);

    /**
     * Lists immutable Workforce-sourced cost snapshots and corrections in stable ID order.
     * @param actor administrator, because the view can reveal employee-cost data
     * @param entityId owning legal entity
     * @param projectId owning project
     * @param page zero-based page
     * @param size page size, 1–100
     * @return bounded result page
     */
    ProjectPage<ProjectCostSnapshot> searchCostSnapshots(Actor actor, long entityId, long projectId,
                                                          int page, int size);

    /**
     * Calculates entity-scoped management estimates from the project budget, approved cost snapshots and
     * accepted milestone amounts. Budget variance is approved cost minus budget; remaining budget is budget minus
     * approved cost; estimated margin is accepted milestone amount minus approved cost. All values use the project
     * currency with no conversion, and the result does not represent accounting profit or post entries.
     * @param actor administrator, because the result includes employee-cost totals
     * @param entityId owning legal entity
     * @param projectId owning project
     * @return exact functional-currency estimates, with zero cost or milestone totals when their rows are absent
     * @throws IllegalArgumentException when the project does not belong to the selected entity
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    ProjectCostSummary costSummary(Actor actor, long entityId, long projectId);
}
