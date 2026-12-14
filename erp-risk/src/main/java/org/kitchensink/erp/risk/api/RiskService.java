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

    /** Creates an OPEN mitigation task on an APPROVED/ACCEPTED/MITIGATING risk item. */
    long createMitigation(Actor actor, long entityId, long riskItemId, String title,
                          String description, String assignee, LocalDate dueOn);

    /** Completes a mitigation with a required evidence note (append-only history via item). */
    void completeMitigation(Actor actor, long entityId, long mitigationId, String evidenceNote);

    /** Reads one mitigation. */
    RiskMitigation mitigation(Actor actor, long entityId, long mitigationId);

    /** Lists mitigations for a risk item. */
    List<RiskMitigation> mitigations(Actor actor, long entityId, long riskItemId);

    /**
     * Customer credit exposure: open AR + uninvoiced order net only (no double count).
     * See {@link CustomerCreditExposure} policy note.
     */
    CustomerCreditExposure exposure(Actor actor, long entityId, long crmAccountId, LocalDate asOf);

    /** Supplier concentration from open AP + open PO by supplier. */
    SupplierConcentration concentration(Actor actor, long entityId, LocalDate asOf);

    /** Overdue AR and AP aging buckets from Receivables/Payables public APIs. */
    List<OverdueBalance> overdue(Actor actor, long entityId, LocalDate asOf);

    /**
     * Shocks open foreign-currency AR/AP by ±{@Percent using Pricing rates.
     * Reports illustrative P&amp;L sensitivity = shock% × (foreignAR − foreignAP) in functional.
     */
    FxSensitivity fxSensitivity(Actor actor, long entityId, LocalDate asOf, BigDecimal shockPercent);

    /**
     * Obsolete inventory from Inventory valuation/layers and last movement age when available.
     */
    ObsoleteInventoryAssessment obsoleteInventory(Actor actor, long entityId, LocalDate asOf,
                                                  int daysSinceReceipt);

    /**
     * Reproducible entity score from live exposures and open incidents.
     * Missing inputs are treated explicitly (component 0 with {@code missingInput} flag).
     */
    RiskScoreComponents score(Actor actor, long entityId, LocalDate asOf);

    /**
     * Applies haircuts to computed exposures, re-scores and persists a named scenario snapshot.
     */
    StressScenarioResult runStress(Actor actor, long entityId, String name, LocalDate asOf,
                                   BigDecimal fxShock, BigDecimal overdueHaircut,
                                   BigDecimal obsoleteHaircut);

    /** Reads a persisted stress scenario. */
    StressScenarioResult scenario(Actor actor, long entityId, long scenarioId);

    /** Searches persisted scenarios by name. */
    RiskPage<StressScenarioResult> searchScenarios(Actor actor, long entityId, String text,
                                                   int page, int size);
}
