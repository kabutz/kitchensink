// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.subscriptions.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.kitchensink.erp.foundation.api.Actor;

/**
 * Public subscription plan, contract, usage and non-posting renewal operations.
 */
public interface SubscriptionService {
    /**
     * Creates an immutable plan for one legal entity.
     *
     * @param actor             administrator
     * @param entityId          owning entity
     * @param code              entity-unique reference
     * @param name              display name
     * @param monthlyFee        non-negative recurring fee
     * @param currency          ISO currency
     * @param includedUnits     non-negative usage allowance
     * @param feePerUnit        non-negative overage rate
     * @param minimumCommitment non-negative monthly minimum
     * @return persisted plan identifier; concurrent exact retries return the same identifier
     */
    long createPlan(Actor actor, long entityId, String code, String name, BigDecimal monthlyFee,
                    String currency, BigDecimal includedUnits, BigDecimal feePerUnit,
                    BigDecimal minimumCommitment);

    /**
     * Searches entity plans by literal code or name.
     */
    SubscriptionPage<SubscriptionPlan> searchPlans(Actor actor, long entityId, String text, int page, int size);

    /**
     * Starts a customer contract with an immutable price snapshot.
     *
     * @param actor     administrator
     * @param entityId  owning entity
     * @param reference entity-unique contract reference
     * @param accountId eligible unmerged CRM customer account
     * @param planId    subscription plan
     * @param startsOn  first service day; historical entry is allowed and audited for catch-up
     * @return persisted contract ID; concurrent exact retries return the same identifier
     */
    long createContract(Actor actor, long entityId, String reference, long accountId,
                        long planId, LocalDate startsOn);

    /**
     * Reads one contract and its current immutable rate snapshot.
     */
    SubscriptionContract contract(Actor actor, long entityId, long contractId);

    /**
     * Reads the contract's actual current unbilled service period start.
     *
     * @param actor      persona with access to the entity
     * @param entityId   owning entity
     * @param contractId contract identifier
     * @return period start that can receive a current usage reading
     */
    LocalDate currentPeriodStart(Actor actor, long entityId, long contractId);

    /**
     * Searches contracts by literal reference, customer or plan and optional status.
     */
    SubscriptionPage<SubscriptionContract> searchContracts(Actor actor, long entityId, String text,
                                                           SubscriptionContractStatus status,
                                                           int page, int size);

    /**
     * Reads all contracts active at the close of one inclusive entity-local business date with their effective terms.
     * This is a read-only, repeatable-read snapshot; it does not use current lifecycle status or create billing effects.
     * A contract is included when it has started by the date and its cancellation date is absent or later than the date.
     * The rate effective on the date is included, and entries are ordered by contract identifier.
     *
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param asOfDate inclusive snapshot date, no later than the entity-local current date
     * @return all active contracts and their latest effective rates, with entity, date and functional-currency metadata
     * @throws IllegalArgumentException if the date is missing or in the future
     * @throws IllegalStateException if an active contract has no effective rate or its currency is inconsistent
     * @throws SecurityException if the actor cannot access the entity
     */
    SubscriptionContractSnapshot contractsAsOf(Actor actor, long entityId, LocalDate asOfDate);

    /**
     * Records a non-retroactive plan change for an active contract.
     * A change before the next billing boundary must fall in the current unpreviewed period.
     *
     * @param actor       administrator
     * @param entityId    owning entity
     * @param contractId  contract to change
     * @param newPlanId   new immutable plan
     * @param effectiveOn effective date, today or later; a mid-cycle change is prorated
     * @param reason      nonblank explanation
     */
    void changePlan(Actor actor, long entityId, long contractId, long newPlanId,
                    LocalDate effectiveOn, String reason);

    /**
     * Cancels a contract at a non-retroactive effective date.
     *
     * @param actor       administrator
     * @param entityId    owning entity
     * @param contractId  contract to cancel
     * @param effectiveOn cancellation date, today or later
     * @param reason      nonblank explanation
     */
    void cancelContract(Actor actor, long entityId, long contractId, LocalDate effectiveOn, String reason);

    /**
     * Records usage with a stable retry key for an unbilled period.
     *
     * @param actor       administrator
     * @param entityId    owning entity
     * @param contractId  contract identifier
     * @param periodStart exact service-period start
     * @param sourceKey   stable source identifier for idempotent retries
     * @param quantity    non-negative exact quantity
     * @param recordedOn  entry date
     * @return existing or newly persisted usage row
     */
    SubscriptionUsage recordUsage(Actor actor, long entityId, long contractId, LocalDate periodStart,
                                  String sourceKey, BigDecimal quantity, LocalDate recordedOn);

    /**
     * Creates any due non-posting billing previews, processing missed periods chronologically.
     *
     * @param actor       administrator
     * @param entityId    owning entity
     * @param throughDate inclusive catch-up date
     * @return number of new previews created; existing previews are not duplicated
     */
    int previewRenewals(Actor actor, long entityId, LocalDate throughDate);

    /**
     * Searches entity contracts with unpreviewed periods eligible through an inclusive as-of date.
     * This read does not create previews or advance contract state; viewers may use it.
     *
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param asOfDate inclusive date, no later than today
     * @param text literal, case-insensitive contract-reference substring
     * @param page zero-based page, at most 1000
     * @param size page size from 1 to 100
     * @return matching contracts ordered by reference, with their oldest unpreviewed period and count
     * @throws IllegalArgumentException for an invalid date, filter, entity, or page
     * @throws SecurityException if the actor cannot access the entity
     */
    SubscriptionPage<SubscriptionDueContract> searchDueContracts(Actor actor, long entityId,
                                                                  LocalDate asOfDate, String text,
                                                                  int page, int size);

    /**
     * Reads an entity's immutable renewal previews newest first.
     */
    SubscriptionPage<SubscriptionBillingPreview> searchBillingPreviews(Actor actor, long entityId,
                                                                       String text, int page, int size);

    /**
     * Resolves one persisted renewal preview to a stable, read-only billing source.
     * The preview remains PREVIEW; this operation does not infer tax, create an invoice, or consume the preview.
     *
     * @param actor persona with read access to the entity
     * @param entityId owning legal entity
     * @param previewId persisted preview identifier
     * @return the preview snapshot, contract customer account ID, and stable source key
     * @throws IllegalArgumentException if the preview does not belong to the requested entity
     * @throws SecurityException if the actor cannot access the entity
     */
    SubscriptionBillingSource resolveBillingSource(Actor actor, long entityId, long previewId);

    /**
     * Reads usage readings for one contract and service period.
     */
    List<SubscriptionUsage> usage(Actor actor, long entityId, long contractId, LocalDate periodStart);

    /**
     * Reads immutable rate snapshots effective for a contract, oldest first.
     */
    List<SubscriptionRateSnapshot> rateHistory(Actor actor, long entityId, long contractId);

    /**
     * Reads the append-only lifecycle timeline for a contract, newest first.
     */
    List<SubscriptionHistoryEvent> history(Actor actor, long entityId, long contractId);
}
