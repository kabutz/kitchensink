// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.kitchensink.erp.foundation.api.Actor;

/**
 * Public risk commands and queries.
 * Scores are illustrative, not predictive. Exposure uses real Receivables, Sales,
 * Payables, Procurement, Inventory and Pricing public APIs — never fake metrics.
 * Currency amounts normalize to the entity functional currency via Pricing FX
 * observations; missing rates exclude the amount and set {@code missingFx}.
 */
public interface RiskService {
    /** Reads scoring weights (defaults when unset). */
    RiskSettings settings(Actor actor, long entityId);

    /**
     * Sets scoring weights; each &gt;= 0 and the six weights must sum to 1.000000
     * within 1e-6.
     */
    void configureWeights(Actor actor, long entityId, BigDecimal wCredit, BigDecimal wSupplier,
                          BigDecimal wOverdue, BigDecimal wFx, BigDecimal wInventory,
                          BigDecimal wIncident);

    /** Creates or replaces the optional credit limit for a CRM account. */
    void setCreditLimit(Actor actor, long entityId, long crmAccountId, String currency,
                        BigDecimal creditLimit);

    /** Reads the credit limit for an account, or null when unset. */
    RiskCreditLimit creditLimit(Actor actor, long entityId, long crmAccountId);

    /**
     * Creates a DRAFT risk item. Inherent score =
     * {@code round(likelihood * impact / 100)} clipped to 0–100.
     */
    long createRiskItem(Actor actor, long entityId, String category, String title,
                        String description, int inherentLikelihood, int inherentImpact);

    /** Updates a DRAFT or REJECTED risk item's descriptive fields and inherent components. */
    void updateRiskItem(Actor actor, long entityId, long riskItemId, String category,
                        String title, String description, int inherentLikelihood,
                        int inherentImpact);

    /** Reads one risk item. */
    RiskItem riskItem(Actor actor, long entityId, long riskItemId);

    /** Searches risk items by title/category with optional status. */
    RiskPage<RiskItem> searchRiskItems(Actor actor, long entityId, String text,
                                       RiskItemStatus status, int page, int size);

    /** DRAFT or REJECTED → SUBMITTED. */
    void submitRiskItem(Actor actor, long entityId, long riskItemId);

    /** SUBMITTED → APPROVED. */
    void approveRiskItem(Actor actor, long entityId, long riskItemId, String note);

    /** SUBMITTED → ACCEPTED (accept without further mitigation). */
    void acceptRiskItem(Actor actor, long entityId, long riskItemId, String note);

    /** SUBMITTED → REJECTED with required reason (editable again as REJECTED). */
    void rejectRiskItem(Actor actor, long entityId, long riskItemId, String reason);

    /** APPROVED or ACCEPTED → MITIGATING. */
    void startMitigating(Actor actor, long entityId, long riskItemId);

    /** APPROVED, ACCEPTED or MITIGATING → CLOSED. */
    void closeRiskItem(Actor actor, long entityId, long riskItemId, String note);

    /** Append-only lifecycle history oldest first. */
    List<RiskItemHistory> riskItemHistory(Actor actor, long entityId, long riskItemId);

    /** Registers an OPEN operational incident optionally linked to a risk item. */
    long createIncident(Actor actor, long entityId, Long riskItemId, String title,
                        String description, int severity, LocalDate occurredOn);

    /** Closes an OPEN incident. */
    void closeIncident(Actor actor, long entityId, long incidentId);

    /** Reads one incident. */
    RiskIncident incident(Actor actor, long entityId, long incidentId);

    /** Searches incidents by title with optional status. */
    RiskPage<RiskIncident> searchIncidents(Actor actor, long entityId, String text,
                                           String status, int page, int size);

    /**
     * Counts open operational incidents in severity bands without paging incident rows.
     *
     * @param actor persona with read access to the entity
     * @param entityId owning legal entity
     * @return counts for LOW, MEDIUM, HIGH and CRITICAL bands, plus the total open count
     * @throws IllegalArgumentException if the actor or entity is missing or invalid
     * @throws SecurityException if the actor cannot access the entity
     */
    RiskIncidentSeverityCounts openIncidentCountsBySeverity(Actor actor, long entityId);

    /** Creates an OPEN mitigation task on an APPROVED/ACCEPTED/MITIGATING risk item. */
    long createMitigation(Actor actor, long entityId, long riskItemId, String title,
                          String description, String assignee, LocalDate dueOn);

    /** Completes a mitigation with a required evidence note (append-only history via item). */
    void completeMitigation(Actor actor, long entityId, long mitigationId, String evidenceNote);

    /** Requests approval for an OPEN mitigation; a rejected request may be resubmitted. */
    void requestMitigationApproval(Actor actor, long entityId, long mitigationId, String note);

    /** Approves a mitigation with PENDING approval. */
    void approveMitigation(Actor actor, long entityId, long mitigationId, String note);

    /** Rejects a mitigation approval request with a required reason. */
    void rejectMitigation(Actor actor, long entityId, long mitigationId, String reason);

    /** Reads one mitigation. */
    RiskMitigation mitigation(Actor actor, long entityId, long mitigationId);

    /** Lists mitigations for a risk item. */
    List<RiskMitigation> mitigations(Actor actor, long entityId, long riskItemId);

    /** Lists current approval states for the mitigations on a risk item. */
    List<RiskMitigationApproval> mitigationApprovals(Actor actor, long entityId, long riskItemId);

    /** Reads append-only approval history for one mitigation. */
    List<RiskMitigationApprovalHistory> mitigationApprovalHistory(Actor actor, long entityId,
                                                                   long mitigationId);

    /**
     * Customer credit exposure: open AR + uninvoiced order net only (no double count).
     * See {@link CustomerCreditExposure} policy note. FX amounts use the newest Pricing
     * observation on or before {@code asOf}; an eligible direct pair is preferred, with an
     * inverse quote used only when no eligible direct quote exists.
     */
    CustomerCreditExposure exposure(Actor actor, long entityId, long crmAccountId, LocalDate asOf);

    /**
     * Computes supplier concentration from open posted AP and unreceived, unbilled PO net.
     * A PO line contributes {@code max(0, ordered - cancelled - max(received, billed)) * price};
     * billed is the lifetime posted invoice quantity, including settled or credited invoices.
     * Credits/payments reduce AP without reopening PO quantities. See {@link SupplierConcentration}.
     *
     * @param actor persona with read access to the selected entity
     * @param entityId owning legal entity
     * @param asOf conversion-rate date; the query reads current source states
     * @return functional-currency totals, supplier shares and concentration indices
     * @throws IllegalArgumentException if the entity or date is invalid
     * @throws SecurityException if the persona cannot read this entity
     */
    SupplierConcentration concentration(Actor actor, long entityId, LocalDate asOf);

    /** Overdue AR and AP aging buckets from Receivables/Payables public APIs. */
    List<OverdueBalance> overdue(Actor actor, long entityId, LocalDate asOf);

    /**
     * Applies a signed percentage shock to open foreign-currency AR/AP using Pricing rates.
     * Uses the same as-of direct-then-inverse quote selection as {@link #exposure}; reports
     * illustrative P&amp;L sensitivity = shock% × (foreignAR − foreignAP) in functional currency.
     */
    FxSensitivity fxSensitivity(Actor actor, long entityId, LocalDate asOf, BigDecimal shockPercent);

    /**
     * Obsolete inventory from Inventory valuation/layers and last movement age when available.
     */
    ObsoleteInventoryAssessment obsoleteInventory(Actor actor, long entityId, LocalDate asOf,
                                                  int daysSinceReceipt);

    /**
     * Computes a reproducible entity score from all customer accounts, live financial exposures,
     * inventory valuation and open incidents. Each component is clipped to 0–100, and the total
     * is the sum of the six configured weights multiplied by their component scores, rounded to
     * four decimal places using HALF_UP. Bands are LOW below 30, MEDIUM below 60, HIGH below 80,
     * and CRITICAL from 80. The score is a live read-only result; unchanged source records and
     * weights produce the same result, but individual calls are not persisted.
     *
     * <p>Known empty inputs contribute zero and are identified by stable reason codes in the
     * returned note. Missing FX rates exclude only the unconvertible amounts and are reported by
     * currency pair. Missing inventory movement history is reported rather than treating those
     * lines as obsolete. FX selection scans Pricing's newest-first pages until an observation on
     * or before {@code asOf} is found; direct rates multiply, inverse rates divide with
     * {@code DECIMAL64}, and the functional-currency amount rounds HALF_UP to two decimals.
     * Unexpected failures from a required source API propagate; they are not
     * reported as a zero-risk score.
     *
     * @param actor persona with access to the selected entity
     * @param entityId owning legal entity
     * @param asOf date used for financial exposure and inventory assessment
     * @return component scores, weighted total, band and explicit missing-input note
     * @throws IllegalArgumentException when the actor, entity or date is invalid
     */
    RiskScoreComponents score(Actor actor, long entityId, LocalDate asOf);

    /**
     * Applies haircuts to computed exposures, re-scores and persists a named scenario snapshot
     * with six component lines and both missing-input assessments. Scenario names are unique within an entity; retrying a name that
     * already exists is rejected without creating another snapshot.
     *
     * @param actor administrator with write access to the selected entity
     * @param entityId owning legal entity
     * @param name entity-unique scenario name
     * @param asOf date used for financial exposure and inventory assessment
     * @param fxShock FX shock percentage
     * @param overdueHaircut overdue component haircut percentage
     * @param obsoleteHaircut obsolete inventory haircut percentage
     * @return persisted base/stressed weighted scores, band and component lines
     * @throws IllegalArgumentException when the date or scenario inputs are invalid
     * @throws SecurityException when the actor cannot write to the entity
     */
    StressScenarioResult runStress(Actor actor, long entityId, String name, LocalDate asOf,
                                   BigDecimal fxShock, BigDecimal overdueHaircut,
                                   BigDecimal obsoleteHaircut);

    /** Reads a persisted stress scenario. */
    StressScenarioResult scenario(Actor actor, long entityId, long scenarioId);

    /**
     * Reads immutable base/stressed missing-input assessments saved with a scenario.
     * Pre-V22002 scenarios return null flags and notes (unknown historical inputs).
     * No live input data is queried or used to reconstruct historical assessments.
     *
     * @param actor persona with read access to the selected entity
     * @param entityId owning legal entity
     * @param scenarioId persisted snapshot identifier
     * @return saved flags and reasons, or null fields for legacy snapshots
     * @throws IllegalArgumentException if the scenario does not belong to this entity
     * @throws SecurityException if the actor cannot read this entity
     */
    StressScenarioInputs scenarioInputs(Actor actor, long entityId, long scenarioId);

    /** Searches persisted scenarios by name. */
    RiskPage<StressScenarioResult> searchScenarios(Actor actor, long entityId, String text,
                                                   int page, int size);

    /**
     * Persists an ordered comparison of two saved scenarios. Differences are compared minus
     * baseline. An exact retry of the same ordered pair returns its existing history record.
     */
    RiskScenarioComparison compareScenarios(Actor actor, long entityId, long baselineScenarioId,
                                            long comparedScenarioId);

    /** Reads one persisted scenario comparison and its immutable source snapshots. */
    RiskScenarioComparison scenarioComparison(Actor actor, long entityId, long comparisonId);

    /** Searches persisted scenario comparisons by either scenario name. */
    RiskPage<RiskScenarioComparison> searchScenarioComparisons(Actor actor, long entityId,
                                                               String text, int page, int size);
}
