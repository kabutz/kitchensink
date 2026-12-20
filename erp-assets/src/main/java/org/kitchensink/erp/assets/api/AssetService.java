// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.kitchensink.erp.foundation.api.Actor;

/** Public entity-scoped asset register, non-posting previews, and immutable ledger-evidence contract. */
public interface AssetService {
    /**
     * Registers a Catalog SKU acquisition draft; no capitalization journal is created. Exact retries compare the
     * original acquisition terms and assignment, independent of later transfers or current Catalog/center status.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param reference entity-unique asset reference
     * @param catalogSkuId active same-entity Catalog SKU
     * @param serialReference fictional serial reference, required for SERIAL SKUs
     * @param acquisitionReference external approved-source reference, not verified here
     * @param acquiredOn non-future acquisition date
     * @param costAmount positive exact two-decimal cost
     * @param residualValue exact two-decimal residual not above cost
     * @param usefulLifeMonths useful life from 1 to 600 months
     * @param method straight-line or declining balance
     * @param decliningAnnualRate annual percent for declining balance, null for straight-line
     * @param costCenterId optional active same-entity Accounting cost center for new acquisitions; original value on
     *                     replay
     * @param idempotencyKey exact-payload replay key
     * @return new or existing DRAFT asset ID; a new asset starts NOT_POSTED and replay never changes evidence
     * @throws IllegalArgumentException if terms are invalid, a new dependency is unavailable, or a replay changes
     *                                  payload
     */
    long registerAcquisition(Actor actor, long entityId, String reference, long catalogSkuId,
                             String serialReference, String acquisitionReference, LocalDate acquiredOn,
                             BigDecimal costAmount, BigDecimal residualValue, int usefulLifeMonths,
                             DepreciationMethod method, BigDecimal decliningAnnualRate, Long costCenterId,
                             String idempotencyKey);

    /**
     * Activates an operational asset register record without changing ledger evidence.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param assetId asset to activate
     * @param inServiceOn non-future date on or after acquisition
     * @param activationNote operational activation note
     * @return updated operational asset
     */
    Asset activateAsset(Actor actor, long entityId, long assetId, LocalDate inServiceOn,
                        String activationNote);

    /**
     * Reads one entity-owned asset snapshot.
     * @param actor administrator because the record contains financial values
     * @param entityId owning legal entity
     * @param assetId asset to read
     * @return entity-owned asset snapshot
     */
    Asset asset(Actor actor, long entityId, long assetId);

    /**
     * Searches the entity register by literal reference/SKU/serial text in stable ID order.
     * @param actor administrator because asset costs are sensitive
     * @param entityId owning legal entity
     * @param text literal search text up to 100 characters
     * @param status optional exact lifecycle filter
     * @param page zero-based page, 0–1000
     * @param size page size, 1–100
     * @return bounded stable-ID page
     */
    AssetPage<Asset> searchAssets(Actor actor, long entityId, String text, AssetStatus status,
                                  int page, int size);

    /**
     * Produces one idempotent monthly depreciation preview using effective estimates and approved prior previews.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param assetId IN_SERVICE asset
     * @param periodStartsOn first day of a month
     * @param periodEndsOn last day of the same month
     * @param idempotencyKey asset-period replay key
     * @return exact non-posting PREVIEW calculation
     */
    DepreciationPreview previewDepreciation(Actor actor, long entityId, long assetId,
                                            LocalDate periodStartsOn, LocalDate periodEndsOn,
                                            String idempotencyKey);

    /**
     * Marks a calculation preview accepted for register close; repeated or concurrent confirmation returns the
     * existing accepted state and does not append a second transition event. It still has no ledger effect.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param previewId depreciation preview to accept
     * @return APPROVED_PREVIEW calculation; never a posted journal
     * @throws IllegalArgumentException when the preview does not belong to the entity
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    DepreciationPreview approveDepreciationPreview(Actor actor, long entityId, long previewId);

    /**
     * Changes estimates prospectively without editing prior previews; the proposed terms must preserve a calculable
     * next period and fit the effective carrying value after same-month impairment previews.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param assetId IN_SERVICE asset
     * @param effectiveOn first day of the next uncalculated month after all earlier depreciation periods are approved
     * @param residualValue exact revised residual no higher than effective carrying value after same-month impairments
     * @param usefulLifeMonths revised total useful life from 1 to 600 months, including the effective month
     * @param method revised depreciation method
     * @param decliningAnnualRate revised annual percentage, null for straight-line
     * @param reason revision rationale
     * @param idempotencyKey exact request replay key
     * @return immutable estimate revision
     */
    AssetEstimateRevision reviseEstimates(Actor actor, long entityId, long assetId,
                                          LocalDate effectiveOn, BigDecimal residualValue,
                                          int usefulLifeMonths, DepreciationMethod method,
                                          BigDecimal decliningAnnualRate, String reason,
                                          String idempotencyKey);

    /**
     * Transfers cost-center responsibility within the selected legal entity. Dates cannot precede a later recorded
     * transfer; same-day moves are ordered by persisted transfer ID.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param assetId IN_SERVICE asset
     * @param targetCostCenterId active same-entity cost center, or null to unassign
     * @param transferredOn non-future transfer date on/after service and no earlier than the latest recorded transfer
     * @param reason transfer rationale
     * @param idempotencyKey exact request replay key
     * @return immutable transfer record; no journal is posted
     * @throws IllegalArgumentException if the request or target center is invalid
     * @throws IllegalStateException if the asset cannot transfer or the date precedes a later recorded move
     */
    AssetTransfer transferAsset(Actor actor, long entityId, long assetId, Long targetCostCenterId,
                                LocalDate transferredOn, String reason, String idempotencyKey);

    /**
     * Records a bounded non-posting impairment estimate after validating the known effective-month carrying value.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param assetId IN_SERVICE asset
     * @param effectiveOn first day of the next uncalculated month after all earlier depreciation periods are approved
     * @param amount positive exact impairment within carrying value less residual and existing same-month impairments
     * @param reference entity-unique impairment reference
     * @param reason impairment rationale
     * @param idempotencyKey exact request replay key
     * @return PREVIEW impairment calculation
     */
    AssetImpairmentPreview recordImpairment(Actor actor, long entityId, long assetId,
                                            LocalDate effectiveOn, BigDecimal amount,
                                            String reference, String reason, String idempotencyKey);

    /**
     * Revalidates and accepts an impairment estimate for future register calculations. Repeated or concurrent
     * confirmation returns the existing accepted state without another transition event; no journal is posted.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param impairmentId impairment preview to accept
     * @return accepted non-posting impairment preview
     * @throws IllegalArgumentException when the preview does not belong to the entity
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    AssetImpairmentPreview approveImpairmentPreview(Actor actor, long entityId, long impairmentId);

    /**
     * Records a maintenance event referencing a Payables source document without duplicating its expense.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param assetId existing non-draft asset
     * @param servicedOn non-future maintenance date
     * @param category fictional category
     * @param description safe maintenance description
     * @param sourceReference Payables document reference
     * @param idempotencyKey exact request replay key
     * @return immutable maintenance record
     */
    AssetMaintenanceRecord recordMaintenance(Actor actor, long entityId, long assetId,
                                             LocalDate servicedOn, String category, String description,
                                             String sourceReference, String idempotencyKey);

    /**
     * Disposes an operational asset and returns a non-posting carrying-value/gain-loss estimate.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param assetId IN_SERVICE asset
     * @param disposedOn non-future month-end on/after service; an approved same-month preview is required while useful life
     *                   remains
     * @param proceeds nonnegative exact two-decimal proceeds
     * @param reference entity-unique disposal reference
     * @param reason disposal rationale
     * @param idempotencyKey exact request replay key
     * @return disposal estimate using the approved month or the final accepted carrying value; no journal or cash receipt
     *         is posted
     */
    AssetDisposalPreview disposeAsset(Actor actor, long entityId, long assetId, LocalDate disposedOn,
                                      BigDecimal proceeds, String reference, String reason,
                                      String idempotencyKey);

    /**
     * Closes one asset-register month after each asset's eligible depreciation preview is approved; completed schedules
     * need no zero-value preview.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param periodStartsOn first day of a month
     * @param periodEndsOn last day of the same month
     * @param reason register-close rationale
     * @param idempotencyKey exact close replay key
     * @return CLOSED_PREVIEW status; Accounting remains unchanged
     */
    AssetPeriodClose closeAssetPeriod(Actor actor, long entityId, LocalDate periodStartsOn,
                                      LocalDate periodEndsOn, String reason, String idempotencyKey);

    /**
     * Returns register-only acquisition, depreciation, impairment and disposal estimates.
     * @param actor administrator
     * @param entityId owning legal entity
     * @return register totals in functional currency, not ledger reconciliation
     */
    AssetRegisterSummary registerSummary(Actor actor, long entityId);

    /**
     * Groups non-disposed register values by each asset's current cost-center assignment.
     * Drafts are included and counted separately; this register estimate is not a ledger reconciliation.
     * @param actor administrator because the report contains financial values
     * @param entityId owning legal entity
     * @return stable rows ordered with unassigned assets first, then by cost-center ID
     */
    List<AssetCostCenterSummary> costCenterReport(Actor actor, long entityId);

    /**
     * Reconciles posted capitalization, depreciation, impairment and disposal evidence with mapped ledger balances.
     * The cutoff is inclusive; unposted previews and confirmed disposals without posted evidence are excluded. Posted
     * disposal facts reduce cost and accumulated contra balances, while proceeds, gain and loss are excluded; an
     * Accounting reversal restores those amounts from its inclusive journal date.
     * @param actor administrator because the result contains financial values
     * @param entityId owning legal entity
     * @param asOf inclusive date for both Assets evidence and Accounting balances
     * @return posted register evidence, mapped ledger balances, and ledger-minus-register variances
     * @throws IllegalArgumentException if the cutoff date is missing or a ledger mapping is unavailable
     * @throws IllegalStateException if evidence is inconsistent or control-account mappings are ambiguous
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    AssetLedgerReconciliation ledgerReconciliation(Actor actor, long entityId, LocalDate asOf);

    /**
     * Lists immutable estimate revisions in effective-date/ID order.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param assetId entity-owned asset
     * @return estimate revision history
     */
    List<AssetEstimateRevision> estimateRevisions(Actor actor, long entityId, long assetId);

    /**
     * Lists monthly depreciation previews in period order.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param assetId entity-owned asset
     * @return immutable preview history
     */
    List<DepreciationPreview> depreciationPreviews(Actor actor, long entityId, long assetId);

    /**
     * Lists same-entity transfers in stable ID order.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param assetId entity-owned asset
     * @return transfer history
     */
    List<AssetTransfer> transfers(Actor actor, long entityId, long assetId);

    /**
     * Reads stable facts for one approved depreciation/impairment preview or confirmed disposal.
     * The result includes the historical cost center and a deterministic proposed Accounting source identity; it does
     * not create a journal or establish positive disposal proceeds as a receivable.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param assetId entity-owned asset
     * @param eventType source event category
     * @param eventId persisted entity-scoped source event identifier
     * @return immutable financial source facts
     * @throws IllegalArgumentException if the asset or event is not owned by the selected entity/asset
     * @throws IllegalStateException if a preview is not approved or transfer history cannot establish the assignment
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    AssetPostingSource postingSource(Actor actor, long entityId, long assetId,
                                     AssetPostingSourceType eventType, long eventId);

    /**
     * Lists maintenance events in service-date/ID order.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param assetId entity-owned asset
     * @return source-referenced maintenance log
     */
    List<AssetMaintenanceRecord> maintenanceRecords(Actor actor, long entityId, long assetId);

    /**
     * Lists impairment estimates in effective-date/ID order.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param assetId entity-owned asset
     * @return impairment preview history
     */
    List<AssetImpairmentPreview> impairmentPreviews(Actor actor, long entityId, long assetId);

    /**
     * Reads an optional disposal estimate for an entity-owned asset.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param assetId entity-owned asset
     * @return disposal estimate or null if not disposed
     */
    AssetDisposalPreview disposalPreview(Actor actor, long entityId, long assetId);

    /**
     * Records immutable capitalization, depreciation or impairment evidence for an Accounting journal already posted
     * by its owner. Depreciation and impairment must match an approved Assets preview and active capitalization
     * evidence; Assets never creates or reverses the journal. Calls join the caller's transaction so a coordinator
     * can commit its posting result and this evidence atomically.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param assetId entity-owned registered asset
     * @param request stable event source, Workflow posting ID, posted journal ID, and disposal receivable identity when required
     * @return the new or exactly replayed evidence entry
     * @throws IllegalArgumentException if the asset, source or journal is invalid or a retry changes its payload
     * @throws IllegalStateException if the journal is not posted or its lines do not match the asset cost, approved
     *                               preview, or confirmed disposal vector
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    AssetLedgerPosting recordLedgerPosting(Actor actor, long entityId, long assetId,
                                           AssetLedgerPostingRequest request);

    /**
     * Records the exact Accounting reversal of one capitalization evidence entry.
     * Active dependent previews or a confirmed disposal block this operation.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param assetId entity-owned registered asset
     * @param originalEvidenceId capitalization evidence being reversed
     * @param reversalJournalId posted Accounting reversal journal
     * @param reversalReference Accounting reversal journal reference
     * @param reversalDate Accounting reversal effective date
     * @param reason reason used to create the Accounting reversal
     * @return the new or exactly replayed reversal evidence entry
     * @throws IllegalArgumentException if the evidence or linked Accounting reversal is invalid
     * @throws IllegalStateException if dependent asset events remain active
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    AssetLedgerPosting recordCapitalizationReversal(Actor actor, long entityId, long assetId,
                                                     long originalEvidenceId, long reversalJournalId,
                                                     String reversalReference, LocalDate reversalDate, String reason);

    /**
     * Reads one entity- and asset-scoped ledger evidence entry by its stable event key.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param assetId entity-owned asset
     * @param eventType supported capitalization, depreciation, impairment or capitalization-reversal event type
     * @param eventSourceType stable event source type
     * @param eventSourceReference stable event source reference
     * @return matching evidence, or empty when no evidence has been recorded
     * @throws IllegalArgumentException if the event key is malformed or unsupported
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    Optional<AssetLedgerPosting> ledgerPosting(Actor actor, long entityId, long assetId,
                                               AssetLedgerPostingEventType eventType,
                                               String eventSourceType, String eventSourceReference);

    /**
     * Lists immutable ledger evidence for one entity-owned asset, ordered by effective date and evidence ID.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param assetId entity-owned asset
     * @return immutable evidence history
     * @throws IllegalArgumentException if the asset is not owned by the selected entity
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    List<AssetLedgerPosting> ledgerPostings(Actor actor, long entityId, long assetId);

    /**
     * Reviews eligible same-entity transfer facts without changing the register, history or ledger.
     * @param actor administrator
     * @param entityId owning entity
     * @param assetId in-service asset
     * @param targetCostCenterId active same-entity center, or null for unassigned
     * @param transferredOn valid effective date
     * @return reviewed asset and opaque revision for guarded confirmation
     */
    AssetActionReview reviewTransfer(Actor actor, long entityId, long assetId,
                                    Long targetCostCenterId, LocalDate transferredOn);

    /**
     * Reviews eligible month-end disposal carrying value without changing state, history or ledger.
     * @param actor administrator
     * @param entityId owning entity
     * @param assetId in-service asset
     * @param disposedOn non-future month-end after service and accepted required depreciation
     * @param proceeds exact nonnegative proceeds in entity currency
     * @return current asset, opaque revision and exact carrying value; gain/loss is proceeds minus carrying value
     */
    AssetActionReview reviewDisposal(Actor actor, long entityId, long assetId,
                                    LocalDate disposedOn, BigDecimal proceeds);

    /**
     * Confirms a reviewed transfer, checking the revision and all command rules under one asset lock.
     * Exact committed retries retain normal transfer idempotency; new stale commands are rejected.
     * @param actor administrator
     * @param entityId owning entity
     * @param assetId reviewed asset
     * @param targetCostCenterId reviewed target center, or null
     * @param transferredOn reviewed date
     * @param reason reviewed reason
     * @param idempotencyKey stable command key
     * @param reviewedRevision revision returned by reviewTransfer
     * @return saved transfer; never a journal
     * @throws IllegalStateException for stale review or invalid lifecycle
     */
    AssetTransfer confirmTransfer(Actor actor, long entityId, long assetId, Long targetCostCenterId,
                                  LocalDate transferredOn, String reason, String idempotencyKey, long reviewedRevision);

    /**
     * Confirms a reviewed disposal atomically with stale-revision and current eligibility checks.
     * Exact committed retries retain normal disposal idempotency. Changes only the operational register.
     * @param actor administrator
     * @param entityId owning entity
     * @param assetId reviewed asset
     * @param disposedOn reviewed month-end
     * @param proceeds reviewed exact proceeds
     * @param reference reviewed disposal reference
     * @param reason reviewed reason
     * @param idempotencyKey stable command key
     * @param reviewedRevision revision returned by reviewDisposal
     * @return persisted non-posting disposal estimate
     * @throws IllegalStateException for stale review or invalid lifecycle
     */
    AssetDisposalPreview confirmDisposal(Actor actor, long entityId, long assetId, LocalDate disposedOn,
                                        BigDecimal proceeds, String reference, String reason,
                                        String idempotencyKey, long reviewedRevision);
}