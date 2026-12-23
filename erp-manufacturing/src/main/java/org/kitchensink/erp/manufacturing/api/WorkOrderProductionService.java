// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.kitchensink.erp.foundation.api.Actor;

/** Persists work-order production commands, cost evidence and gated completion without receiving finished output. */
public interface WorkOrderProductionService {
    /** Releases a draft work order and appends its state history and audit event.
     * An exact reason retry returns the prior released snapshot without another event or audit.
     * @param actor administrator releasing the order
     * @param entityId owning legal entity
     * @param workOrderId persisted work-order identifier
     * @param reason required release explanation
     * @return released immutable work-order snapshot
     * @throws IllegalArgumentException for a missing order, invalid reason, changed retry, or non-draft state
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    WorkOrder release(Actor actor, long entityId, long workOrderId, String reason);

    /** Records a verified issue run, moving the first released order to in-progress atomically.
     * An exact retry returns the stored run unchanged without another event or audit.
     * @param actor administrator recording the run
     * @param entityId owning legal entity
     * @param workOrderId persisted work-order identifier
     * @param request complete idempotent component selection
     * @return immutable run with verified Inventory evidence
     * @throws IllegalArgumentException for missing, foreign, invalid or conflicting evidence or changed key reuse
     * @throws IllegalStateException when the evidence port is unavailable
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    ProductionRun recordComponentIssueRun(Actor actor, long entityId, long workOrderId,
                                          ComponentIssueRunRequest request);

    /** Calculates the canonical v2 parent fingerprint for a report request without reading or changing business state.
     * The actor must be an administrator with access to the legal entity; actor identity and request key are excluded
     * from the digest. This method does not lock the work order or call Inventory.
     * @param actor administrator authorized for the entity
     * @param entityId owning legal entity
     * @param workOrderId positive work-order identifier
     * @param request complete output-report request
     * @return lowercase hexadecimal SHA-256 digest of the canonical v2 request bytes
     * @throws IllegalArgumentException for an invalid entity or work-order identifier
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    String outputReportRequestFingerprint(Actor actor, long entityId, long workOrderId,
                                          OutputReportRequest request);

    /** Records an immutable partial output report and its explicit input, operation, and optional receipt links.
     * Workflow must acquire its legal-entity and Inventory source-line locks before calling; this method takes the
     * work-order row lock only after any Inventory evidence reads. An exact retry returns the saved report; changed
     * reuse of the request key is rejected.
     * @param actor administrator recording the report
     * @param entityId owning legal entity
     * @param workOrderId persisted work-order identifier
     * @param request complete output quantities and source links
     * @return immutable persisted output report
     * @throws IllegalArgumentException for invalid, foreign, conflicting, or over-capacity evidence
     * @throws IllegalStateException when the work order has no frozen operation or receipt evidence is unavailable
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    OutputReport recordOutputReport(Actor actor, long entityId, long workOrderId, OutputReportRequest request);

    /** Records a Workflow-authorized report after verifying its Inventory material-disposition evidence.
     * The expected fingerprint and evidence references are separate from caller-controlled request data.
     * @param actor administrator authorized for the entity
     * @param entityId owning legal entity
     * @param workOrderId positive work-order identifier
     * @param request complete output-report request
     * @param expectedRequestFingerprint v2 parent fingerprint computed by this service before Inventory effects
     * @param materialDispositionEvidence exact Workflow-generated references for every input allocation
     * @return the immutable saved report, including verified value and tracking evidence
     */
    OutputReport recordOutputReport(Actor actor, long entityId, long workOrderId, OutputReportRequest request,
                                    String expectedRequestFingerprint,
                                    List<OutputMaterialDispositionEvidenceRef> materialDispositionEvidence);

    /** Reads one persisted entity-owned output report and its immutable genealogy links.
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param reportId persisted report identifier
     * @return immutable output report
     * @throws IllegalArgumentException when the report does not exist for the entity
     * @throws SecurityException when the actor cannot access the entity
     */
    OutputReport outputReport(Actor actor, long entityId, long reportId);

    /** Reads one repeatable, entity-owned aggregate of immutable output reports by inclusive business-date range.
     * The snapshot groups exact good, scrap, and rework quantities by captured finished SKU and base unit; reports
     * recorded after {@code generatedAt} are excluded. It performs no writes or audit effects.
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param startsOn inclusive first output business date
     * @param endsOn inclusive last output business date, no later than the entity-local date at generation
     * @param generatedAt report-generation cutoff, not later than the source clock
     * @return immutable aggregate and its source-snapshot time, with an empty row list when no output is present
     * @throws IllegalArgumentException for an invalid entity, date range, or future generation time
     * @throws IllegalStateException when persisted output evidence is inconsistent
     * @throws SecurityException when the actor cannot access the entity
     */
    ManufacturingYieldSnapshot yieldSnapshot(Actor actor, long entityId, LocalDate startsOn, LocalDate endsOn,
                                              Instant generatedAt);

    /** Confirms actual minutes for one frozen operation and persists its labor and overhead evidence atomically.
     * An exact retry returns the prior confirmation and allocation identifiers without another audit event.
     * Workflow owns the legal-entity lock and acquires it before this service locks the work-order row;
     * standalone callers lock only the work order, and Manufacturing never locks the legal entity.
     * @param actor administrator confirming the operation
     * @param entityId owning legal entity
     * @param workOrderId persisted work-order identifier
     * @param request operation, actual minutes, date, and stable retry key
     * @return immutable confirmation and its two cost allocations
     * @throws IllegalArgumentException for an invalid, missing, or conflicting confirmation or absent effective rate
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    OperationConfirmation confirmOperation(Actor actor, long entityId, long workOrderId,
                                           OperationConfirmationRequest request);

    /** Reverses an unconsumed operation confirmation without deleting its original rows.
     * An exact retry returns the prior reversal; a reversed or consumed confirmation cannot be reversed again.
     * Workflow owns the legal-entity lock and acquires it before this service locks the work-order row;
     * standalone callers lock only the work order, and Manufacturing never locks the legal entity.
     * @param actor administrator reversing the confirmation
     * @param entityId owning legal entity
     * @param confirmationId persisted confirmation identifier
     * @param requestKey stable entity-local retry key
     * @param reason required operator explanation, from 1 through 200 printable characters
     * @return the immutable confirmation with its reversal evidence
     * @throws IllegalArgumentException for a missing confirmation, invalid input, or conflicting retry
     * @throws IllegalStateException when the work order is completed or either allocation has been consumed
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    OperationConfirmation reverseConfirmation(Actor actor, long entityId, long confirmationId,
                                               String requestKey, String reason);

    /** Reads one entity-owned confirmation, including the immutable applied rates and generated allocations.
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param confirmationId persisted confirmation identifier
     * @return immutable confirmation snapshot
     * @throws IllegalArgumentException when the confirmation does not exist for the entity
     * @throws SecurityException when the actor cannot access the entity
     */
    OperationConfirmation confirmation(Actor actor, long entityId, long confirmationId);

    /** Reads all labor and overhead allocation evidence for one work order in allocation-identifier order.
     * Reversed rows are retained; Workflow marks are created atomically by {@link #markAllocationsPosted}.
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param workOrderId persisted work-order identifier
     * @return immutable entity-scoped allocation snapshots
     * @throws IllegalArgumentException when the work order does not exist for the entity
     * @throws SecurityException when the actor cannot access the entity
     */
    List<ProductionCostAllocation> costAllocations(Actor actor, long entityId, long workOrderId);

    /** Marks authoritative allocations as consumed by one Workflow output report.
     * Ids are validated and processed in ascending order; exact retries return the stored rows without another audit.
     * Workflow owns the legal-entity lock and acquires it before this service locks the work-order row;
     * standalone callers lock only the work order, and Manufacturing never locks the legal entity.
     * @param actor administrator posting the allocations
     * @param entityId owning legal entity
     * @param workOrderId persisted work-order identifier
     * @param allocationIds non-empty, distinct entity-unique allocation identifiers
     * @param workflowReference non-blank output-report reference, at most 100 characters
     * @return authoritative allocation snapshots ordered by allocation identifier
     * @throws IllegalArgumentException for invalid, foreign, reversed, or differently marked allocations
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    List<ProductionCostAllocation> markAllocationsPosted(Actor actor, long entityId, long workOrderId,
                                                          List<Long> allocationIds, String workflowReference);

    /** Completes an in-progress work order only after all frozen operations are confirmed and all active costs are
     * consumed by at least one Workflow output report. A no-routing order or an order with no consumed output
     * report cannot complete, including when its active total cost is zero.
     * Workflow owns the legal-entity lock and acquires it before this service locks the work-order row;
     * standalone callers lock only the work order, and Manufacturing never locks the legal entity.
     * @param actor administrator completing the order
     * @param entityId owning legal entity
     * @param workOrderId persisted work-order identifier
     * @return completed immutable work-order snapshot
     * @throws IllegalStateException when the order state or production-completion gate is invalid
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    WorkOrder complete(Actor actor, long entityId, long workOrderId);

    /** Reads one persisted run after checking same-entity authorization.
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param productionRunId persisted run identifier
     * @return immutable run and line snapshots
     * @throws IllegalArgumentException when the entity-owned run does not exist
     * @throws SecurityException when the actor cannot access the entity
     */
    ProductionRun productionRun(Actor actor, long entityId, long productionRunId);

    /** Searches one work order's runs with bounded pagination.
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param workOrderId persisted work-order identifier
     * @param page zero-based page, from 0 through 1000
     * @param size page size, from 1 through 100
     * @return immutable page ordered by run sequence
     * @throws IllegalArgumentException for a missing order or invalid bounds
     * @throws SecurityException when the actor cannot access the entity
     */
    ProductionRunPage searchProductionRuns(Actor actor, long entityId, long workOrderId, int page, int size);
}