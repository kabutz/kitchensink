<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Workflow — cross-module coordination

AI-generated educational example. Not production software.

This first Workflow slice confirms a packed Fulfillment shipment using its explicit physical date, reads immutable
stock effects through the Fulfillment API, posts one COGS/inventory journal for each nonzero movement line, and
stores a durable run with per-line journal or `NO_VALUE` evidence. Exact retries return the stored result; a
changed date, inconsistent source, or already-confirmed shipment without a Workflow run is rejected.

## Business rules

- `WF-SHIP-COGS-01`: physical confirmation, Sales quantity, journal posting, and Workflow evidence share one transaction.
- `WF-SHIP-COGS-02`: source effects must match the requested entity, shipment, physical date, and functional currency.
- `WF-SHIP-COGS-03`: each `(entity, movement, line)` source posts at most once; nonzero cost is `-stockValueChange`,
  debited to mapped COGS and credited to mapped Inventory without re-rounding.
- `WF-SHIP-COGS-04`: zero-value movement lines persist as `NO_VALUE` and do not create zero journals.
- `WF-SHIP-COGS-05`: entity + shipment + date form the immutable request; exact retries return the saved run and
  conflicting dates or sources fail closed.

The public command runs through the module's interface-based Spring transaction proxy. Fulfillment and Accounting
use the shared transaction-aware JDBC connection, so a failed period check, account mapping, journal, or Workflow
write rolls back physical issue, Sales quantity, journal, and Workflow evidence together. Accounting roles select
the COGS expense and inventory asset accounts. Journal references are `S` plus uppercase base-36 of
`movementId * 2^31 + movementLineNumber`; Accounting source references are `movementId:lineNumber`.

Migration `V23001__shipment_cost_posting.sql` is owned by Workflow under
`META-INF/kitchensink/workflow/db/migration/`. Core issue #207 registers the
module in the root reactor and canonical application, including discovery of
this migration and the module's auto-configuration. The Service invoice
handoff below is a separate API-only Workflow slice with no additional screen.

## Storefront checkout consumption

`CheckoutWorkflowService.consumeApprovedCheckout` reads a complete immutable
checkout source through Storefront's public API and accepts only an approved
pending source from the original administrator, with the supported snapshot
version and the entity's functional currency. It maps the captured addresses,
shipping estimate, FX evidence, line prices, discounts and tax snapshots without
re-running Pricing, then delegates order creation and one Inventory-backed
reservation per line to Sales.

The Workflow-owned `workflow_checkout_consumption` row and Platform audit event
join Sales' order, source snapshot and reservations in one `REQUIRED` transaction.
Sales' entity lock serializes concurrent consumers; an exact retry returns the
stored result, while a changed reference, caller or source version fails closed.
This operation creates no payment, invoice, journal or paid-checkout state, and
does not query Storefront or Sales tables directly. Migration
`V23009__checkout_consumption.sql` owns the durable link.

| Rule | Test evidence |
| --- | --- |
| Approved source, captured financial/address evidence and no repricing | `CheckoutWorkflowServiceTest.consumesCompleteApprovalOnceWithoutRepricingOrSettling` |
| Declined, incomplete, foreign-persona/entity and currency-incompatible sources reject | `CheckoutWorkflowServiceTest.rejectsIneligibleSourcesAndCallersWithoutCreatingSalesEffects` |
| Failed reservation and audit writes roll back all participants | `CheckoutWorkflowServiceTest.insufficientStockRollsBackTheOrderAndAllowsRetry`; `workflowAuditFailureRollsBackAllParticipantsThenRetries` |
| Concurrent exact consumers create one link, order and reservation | `CheckoutWorkflowServiceTest.concurrentExactConsumersConverge` |
| File-H2 reload and V23008 upgrade preserve the source/result and create the Workflow tables | `CheckoutWorkflowServiceTest.consumptionSurvivesFileDatabaseReload`; `migrationUpgradesExistingDatabaseAndPreservesSource` |

## Customer-return disposition and COGS reversal

`CustomerReturnPostingWorkflowService.postReturnDispositionAndReverseCogs` accepts only an inspected Fulfillment
return for an approved, same-entity Sales return. It resolves return effects to original shipment issue lines, reads
their immutable Workflow shipment-cost outcomes, and locks each effective posted source journal through Accounting
before Fulfillment commits the physical restock/scrap disposition. Missing, reversed, legacy physical-only, or
`NO_VALUE` source evidence is never promoted into a new posted COGS source.

Only public Fulfillment effect snapshots determine restored value: restocked lines contribute their cumulative-cent
`stockValueChange`, while scrap contributes zero and remains outside on-hand inventory. Workflow aggregates positive
restock value into one dated Dr Inventory / Cr COGS journal, records no zero-amount journal, and persists the exact
return-movement/source-issue/source-journal links in `workflow_customer_return_posting` and its line table. Exact retries
return the immutable result; changed bins or disposition dates conflict. Owner writes, the return journal, Workflow
evidence and the audit event share one `REQUIRED` transaction. Migration
`V23015__customer_return_disposition_posting.sql` owns the durable mapping. This API adds no route, refund, Receivables
credit, customer-payment or legacy-return recovery operation.

| Rule | Test evidence |
| --- | --- |
| `WF-CUSTOMER-RETURN-01/02` exact source-line restock value and scrap remains zero-value/out of on-hand stock | `ShipmentPostingWorkflowServiceTest.restockReturnPostsOneCogsReversalAndExactRetry`; `scrappedReturnPersistsNoValueWithoutCogsReversal` |
| `WF-CUSTOMER-RETURN-03` partial return cents follow Fulfillment's cumulative original-line deltas | `ShipmentPostingWorkflowServiceTest.partialScrapAndRestockConserveCumulativeCents` |
| `WF-CUSTOMER-RETURN-04/05` missing, reversed, zero-value and legacy physical-only sources fail closed | `ShipmentPostingWorkflowServiceTest.missingOrReversedShipmentCogsEvidenceFailsClosed`; `noValueShipmentReturnKeepsNoJournalOutcome`; `legacyPhysicalReturnCannotBeAdoptedByWorkflow` |
| `WF-CUSTOMER-RETURN-06/07` period/audit rollback, source-lock serialization, concurrent exact retries and file-H2 reload | `ShipmentPostingWorkflowServiceTest.closedPeriodAndAuditFailureRollBackDispositionAndJournal`; `sourceJournalReversalSerializesWithReturnDisposition`; `concurrentExactCustomerReturnDispositionsConverge`; `customerReturnResultSurvivesFileDatabaseReload` |

## Settled checkout return, credit and allocated refund

`CheckoutWorkflowService.returnAndRefundCheckout` accepts a partial merchandise return only for a fully settled,
same-entity Storefront checkout and its original administrator persona. It reuses the settlement's immutable Sales
order, posted invoice, payment and exact allocation reference; current prices and taxes are not recalculated. The
command requests and approves the Sales authorization, receives and inspects its Fulfillment lines, posts the
physical restock/scrap and any source-cost COGS reversal through `CustomerReturnPostingWorkflowService`, then asks
Receivables to credit the exact invoice-line quantities and refund that allocation. Shipping is not prorated or
credited. One supplied business date is used for physical disposition, credit and cash refund; no gateway, carrier or
web route is involved.

The settlement row serializes return/refund commands for a checkout. Owner writes, the durable
`workflow_checkout_refund` source-to-return/credit/refund mapping and audit evidence share one `REQUIRED` transaction.
Each refund reference is bound to a canonical request hash: exact retries return the saved identity, including after a
file-H2 reload, while changed lines, inspection outcomes, references, date, bin or persona reject. Distinct references
can authorize successive partial returns, subject to Sales, Fulfillment and Receivables' remaining-quantity and
allocation checks. Migration `V23017__checkout_allocated_refund.sql` owns the durable mapping.

| Rule | Test evidence |
| --- | --- |
| Partial merchandise return uses posted invoice/tax snapshots and leaves shipping uncredited | `CheckoutWorkflowServiceTest.refundsPartialSettledCheckoutThroughOwnerApisAndReplaysDurableResult` |
| Audit failure rolls back Sales, Fulfillment, Inventory, return COGS, credit, cash refund and Workflow evidence | `CheckoutWorkflowServiceTest.refundAuditFailureRollsBackEveryOwnerThenAllowsExactRetry` |
| Concurrent exact refunds converge; declined and non-owner callers create no return/refund effects | `CheckoutWorkflowServiceTest.concurrentExactCheckoutRefundCallersConverge`; `declinedOrUnauthorizedCheckoutRefundHasNoReturnEffects` |
| Exact request identity survives file-H2 reload and the new table upgrades a populated database | `CheckoutWorkflowServiceTest.refundsPartialSettledCheckoutThroughOwnerApisAndReplaysDurableResult`; `migrationUpgradesExistingDatabaseAndPreservesSource` |

## Supplier-return linked credit and original-layer valuation

`SupplierReturnPostingWorkflowService.postSupplierReturnAndCredit` consumes one
recorded Procurement return with one draft, single-line Payables credit linked
to the same posted PO invoice/receipt allocation. It rejects held, legacy or
zero-valued receipt sources without an effective accrual journal, reversed
source receipt/AP journals, closed return/credit periods, foreign entities,
unauthorized actors, and conflicts where the return is already linked to a
different credit.

Within one `REQUIRED` transaction, Workflow serializes on the legal entity,
checks both fiscal dates, asks Inventory to issue the returned quantity only
from the original receipt FIFO layers, and verifies that the exact source-layer
value equals Payables' allocated receipt-accrual credit. Payables then posts
the linked credit under its source-journal guards; Workflow posts the Inventory
and receipt-accrual return journal on `returnedOn` only when the rounded value
is nonzero, records the Procurement financially-posted marker, stores its
cross-module mapping plus the original source bin and exact layer IDs/values, and writes audit evidence.
Payables' `SUPPLIER-CREDIT` journal retains `creditDate`; no FX, landed-cost
allocation, supplier payment/refund, or posted-return reversal is inferred.

Exact retries of the same return/credit pair return the immutable mapping. A
second credit for the same return is rejected. Inventory remains the durable
owner of its supplier-return movement and source-layer allocations; Workflow
stores the linked identities and exact allocation snapshot for replay/audit.
Zero-valued partial returns with a valid original receipt journal retain their
physical movement and credit mapping but do not manufacture a zero-amount
return journal. A receipt whose original source value is zero and has no
receipt-accrual journal fails closed. No web route is added.

Migration `V23016__supplier_return_credit_posting.sql` stores the entity-scoped
return/credit/invoice/receipt/movement/journal mapping and its ordered original
source-layer rows.

| Rule | Test evidence |
| --- | --- |
| `WF-SUPPLIER-RETURN-01/02` eligible linked source, original receipt layer and exact source value | `PurchaseReceiptPostingWorkflowTest.postsPartialReturnsWithCumulativeCentConservation`; `postsOneSerialReturnAgainstItsReceiptLayer` |
| `WF-SUPPLIER-RETURN-03` cumulative-cent allocation permits zero-valued partial movement without a zero journal | `PurchaseReceiptPostingWorkflowTest.postsPartialReturnsWithCumulativeCentConservation`; `zeroValuedReceiptWithoutAccrualJournalFailsClosedBeforeInventory` |
| `WF-SUPPLIER-RETURN-04/05` source reversal, fiscal-period, entity and role guards fail closed | `PurchaseReceiptPostingWorkflowTest.refusesReturnsWhoseReceiptOrInvoiceJournalWasReversed`; `closedCreditPeriodRejectsSupplierReturnBeforePhysicalAndFinancialEffects` |
| `WF-SUPPLIER-RETURN-06` audit failure rolls back Inventory, Payables, Accounting, Procurement and Workflow | `PurchaseReceiptPostingWorkflowTest.auditFailureRollsBackEverySupplierReturnParticipant` |
| `WF-SUPPLIER-RETURN-07/08` exact retry and concurrent callers persist one mapping and credit | `PurchaseReceiptPostingWorkflowTest.postsPartialReturnsWithCumulativeCentConservation`; `concurrentSupplierReturnRetryPersistsOnePosting` |

## Storefront checkout settlement

`CheckoutWorkflowService.settleApprovedCheckout` is a separate approved-source path. It consumes the immutable
Storefront checkout into Sales, picks and packs one shipment through Fulfillment, then asks
`ShipmentPostingWorkflowService` to confirm it and post movement-line COGS. Workflow creates the posted Sales invoice
through `ReceivablesService.createSalesInvoiceWithCapturedLineAmounts`, passing each target-currency merchandise
line's captured net, tax and gross alongside the captured shipping amounts. It does not reconstruct the checkout from
Sales unit prices or re-run Pricing. Receivables records a local simulated payment and allocates its full amount to
that invoice; no external payment gateway or carrier is contacted.

The Workflow-owned `workflow_checkout_settlement` row durably links the checkout, Sales order, confirmed shipment,
shipment COGS run, invoice, payment and allocation reference. Owner APIs, Workflow evidence and the audit event share
one `REQUIRED` transaction. Exact retries return the saved identity; changed references or settlement dates reject.
Only the original administrator may settle an approved, complete, same-entity checkout in the entity's functional
currency. Declined checkouts have no effects, and closed-period or later posting/audit failures roll back every owner.
Returns, credit notes and refunds remain outside this operation. Migration
`V23012__checkout_settlement.sql` owns the durable settlement identity.

| Rule | Test evidence |
| --- | --- |
| `WF-CHECKOUT-SETTLE-01/02` captured merchandise/shipping invoice, shipment linkage, fully allocated payment and exact retry | `CheckoutWorkflowServiceTest.settlesApprovedCheckoutThroughShipmentInvoiceAndPaymentExactlyOnce` |
| `WF-CHECKOUT-SETTLE-03/04` declined and unauthorized attempts have no downstream effects | `CheckoutWorkflowServiceTest.declinedOrUnauthorizedCheckoutSettlementHasNoEffects` |
| `WF-CHECKOUT-SETTLE-05` closed period rolls back the complete settlement | `CheckoutWorkflowServiceTest.closedPeriodRejectsSettlementWithoutPartialEffects` |
| `WF-CHECKOUT-SETTLE-06` audit failure rolls back all owners and permits an exact retry | `CheckoutWorkflowServiceTest.settlementAuditFailureRollsBackAllParticipantsThenRetries` |
| `WF-CHECKOUT-SETTLE-07/08` file-H2 reload and concurrent exact retries preserve one settlement | `CheckoutWorkflowServiceTest.settlementSurvivesFileDatabaseReload`; `concurrentExactSettlementCallersConverge` |

## Service invoice handoff

`ServiceBillingWorkflowService.completeAndBillServiceWork` accepts only an
administrator, a same-entity in-progress Service ticket, and a stable completion
request. It creates or exactly replays the immutable `ServiceBillableWork`
source through Service's public API inside the shared transaction, preserving
the approved customer, bill-to snapshot, invoice date, currency, charge
dispositions and completed line quantities.

For a chargeable source, Workflow resolves the effective `PricingTaxRule` for
each explicit category on the Service invoice date, verifies its net/gross
basis against the authorization, and creates a Receivables `SERVICE` invoice
with source key `SERVICE:<workId>`. It verifies every resulting quantity,
amount, tax snapshot and `taxRuleId`, posts the invoice, then asks Service to
persist the invoice ID and exact Service-line/Receivables-line/tax-rule map.
All owner calls share one transaction: a closed period, invalid mapping,
posting failure or link conflict rolls the invoice, journal and Service link
back together.

If the completed source's total customer charge is zero, Workflow instead
records a Service-owned `NO_CHARGE` outcome. It creates no Receivables draft,
tax calculation, invoice, journal or ledger entry. Exact retries read the
immutable Service outcome; changed invoice IDs, line mappings or outcomes are
rejected. The Service link is the durable query source; Workflow adds no
duplicate result table or cross-module SQL query.

`ServiceBillableInvoiceLink` is persisted by Service migration
`V16009__service_billable_invoice_link.sql`. Receivables adds a typed `SERVICE`
invoice source and `tax_rule_id` invoice-line snapshot in `V11009`–`V11010`.
Receivables retains ownership of the invoice, posting and journal; Service
retains ownership of its source and link; Workflow coordinates only their
published APIs. No billing UI route, worklog, DSO/DPO report, FX conversion or
automatic correction workflow is included.

## Workforce payroll and reimbursement posting

`WorkforcePostingWorkflowService` posts only approved immutable payroll and
reimbursement snapshots through Accounting's public journal API. Payroll uses
the entity-mapped `PAYROLL_EXPENSE`,
`ILLUSTRATIVE_PAYROLL_WITHHOLDING_PAYABLE`, and `NET_PAYROLL_PAYABLE` roles;
reimbursement uses `EMPLOYEE_REIMBURSEMENT_EXPENSE` and
`EMPLOYEE_REIMBURSEMENT_PAYABLE`. All role mappings must be configured for the
entity; absent or inactive mappings fail closed. Payroll amounts come from the
stored line snapshots, and reimbursement posts the exact claim total. No tax,
cash settlement, FX conversion, or payment is inferred.

Each posting records the Accounting journal ID/date through Workforce's
source-owner API, which also consumes reimbursement claims under its unique
entity/claim guard. Workflow, Accounting, Workforce, and Platform audit writes
share one REQUIRED transaction. Source references are `RUN:<runId>`; the
entity-scoped journal references are `WP` plus base-36 payroll run ID or `WR`
plus base-36 reimbursement run ID. Results are derived from the durable
Workforce markers and Accounting journals; Workflow adds no duplicate result
table. Reversals use Accounting's linked reversal API, retain the original
markers, and never release consumed claims.

| Rule | Test evidence |
| --- | --- |
| `WF-WORKFORCE-POST-01` approved payroll snapshot creates one balanced journal and exact retries reuse it | `WorkforcePostingWorkflowServiceTest.postsPayrollRunOnceUsingMappedRolesAndExactSourceTotals` |
| `WF-WORKFORCE-POST-02` reimbursement posts exact approved claim total and consumes claims | `WorkforcePostingWorkflowServiceTest.postsReimbursementOnceAndKeepsClaimsConsumedAfterReversal` |
| `WF-WORKFORCE-POST-03` administrator, source-state, role-map, currency and period guards fail closed | `WorkforcePostingWorkflowServiceTest.rejectsUnauthorizedUnapprovedUnmappedAndClosedPeriodPosting` |
| `WF-WORKFORCE-POST-04` a post-marker/audit failure rolls back journal, source marker and claim consumption | `WorkforcePostingWorkflowServiceTest.auditFailureRollsBackReimbursementJournalAndClaimConsumption` |
| `WF-WORKFORCE-POST-05` postings and reversals use stable source identities, concurrent exact retries and later open periods | `WorkforcePostingWorkflowServiceTest.postsPayrollRunOnceUsingMappedRolesAndExactSourceTotals`; `reversesPayrollInLaterPeriodAfterSourcePeriodCloses`; `concurrentExactPayrollReversalsShareOneReversal`; `postsReimbursementOnceAndKeepsClaimsConsumedAfterReversal` |

| Rule | Test evidence |
| --- | --- |
| `WF-SERVICE-BILL-01` | `ServiceBillingWorkflowTest.postsOneInvoiceForMixedWorkAndReturnsThePersistedLinkOnRetry` |
| `WF-SERVICE-BILL-02` zero charge creates no financial document | `ServiceBillingWorkflowTest.recordsNoChargeWithoutCreatingInvoiceOrJournal` |
| `WF-SERVICE-BILL-03` invoice tax-rule snapshot and line correspondence | `ServiceBillingWorkflowTest.postsOneInvoiceForMixedWorkAndReturnsThePersistedLinkOnRetry`; `ReceivablesServiceTest.createsServiceInvoiceWithStableSourceAndEffectiveTaxRuleId` |
| `WF-SERVICE-BILL-04` rollback on a closed period or posting failure | `ServiceBillingWorkflowTest.closedFiscalPeriodRollsBackInvoiceAndServiceLink`; `rollsBackInvoiceAndLinkWhenAccountingPostFailsThenRetries` |
| `WF-SERVICE-BILL-05` concurrent exact requests post once | `ServiceBillingWorkflowTest.concurrentExactBillingRequestsCreateOneInvoice` |
| `WF-SERVICE-BILL-06` file-H2 persistence reload | `ServiceBillingWorkflowTest.invoiceAndServiceLinkSurviveFileDatabaseReload` |
| `WF-SERVICE-BILL-07` role/entity boundaries and tax-rule refusal | `ServiceBillingWorkflowTest.deniesViewerAndForeignEntityRequests`, `ServiceBillingWorkflowTest.rejectsMissingInvoiceDateTaxRule` |

## Fixed-asset depreciation batch jobs

`FixedAssetDepreciationJobService.previewBatch` reads selected Assets depreciation previews without writing a job or
financial evidence. `executeBatch` persists the normalized selection and delegates each item only to
`FixedAssetPostingWorkflowService.postDepreciation`; the approved preview supplies the exact amount and month-end date.
Each item transaction commits the Accounting journal, Assets evidence and Workflow job result together. A failed item
is retained for explicit recovery without undoing earlier successful postings. The job stores the charge ID, exact
amount, currency, posting date, Accounting journal ID/reference, source reference and Assets evidence ID. A request
key replay returns the original job, while changed selections conflict; recovery never resubmits posted items.

Migration `V23008__fixed_asset_depreciation_batch_jobs.sql` owns the durable job, item and append-only history tables.
No Assets or Accounting tables are written directly; the operator screens below use only the public job and source APIs.

| Rule | Test evidence |
| --- | --- |
| `WF-FA-DEPR-JOB-01` preview reports approved, pending, zero-charge and missing sources without writes | `FixedAssetChargeWorkflowTest.batchPreviewIsReadOnlyAndReportsReadinessAndBoundaries` |
| `WF-FA-DEPR-JOB-02` exact request replay posts each selected preview once and persists exact journal evidence | `FixedAssetChargeWorkflowTest.batchPostsApprovedPreviewsOnceAndReplaysExactRequests` |
| `WF-FA-DEPR-JOB-03` one failed item does not roll back a successful item; recovery retries only unfinished items after file-H2 reload | `FixedAssetChargeWorkflowTest.partialBatchSurvivesReloadAndRecoversOnlyFailedItems` |
| `WF-FA-DEPR-JOB-04` concurrent identical requests share one durable job and one posting | `FixedAssetChargeWorkflowTest.concurrentExactBatchRequestsCreateOneJobAndCharge` |
| `WF-FA-DEPR-JOB-05` viewer and foreign-entity access is refused | `FixedAssetChargeWorkflowTest.batchCommandsDenyViewersAndForeignEntities` |

## Recurring-job operator screens

The administrator-only job landing page is `GET /workflow/jobs`. Subscription billing and fixed-asset depreciation
pages are `GET /workflow/jobs/subscription-billing` and `GET /workflow/jobs/fixed-asset-depreciation`. They live in
Workflow's `web` package and namespaced Thymeleaf templates and render through the shared `page(title, content)` shell.

Each family page selects existing source records and calls the corresponding read-only `previewBatch` operation.
The returned readiness, amounts, dates and currencies are displayed before the administrator can run anything.
Preview state and a generated request key are held in the local session with the selected entity; changing entity
requires a fresh preview. The POST run operation uses the exact server-held selection and synchronously redirects to
`GET /workflow/jobs/{family}/{jobId}`. That detail page shows the persisted summary, per-item results and ordered
history. It offers `POST /workflow/jobs/{family}/{jobId}/recover` only when unfinished items remain and requires an
explicit confirmation. Recovery uses the saved job ID and never resubmits posted or invoiced items.

The Workflow Management navigation entry is visible to administrators and owns only the real landing, family and
job-detail GET patterns. Preview, run and recovery remain POST actions; there is no cross-job history query and no
direct controller access to Workflow, Assets, Subscription or Accounting tables. These screens add no migration.

| Rule | Test evidence |
| --- | --- |
| `WF-JOBS-UI-01` route metadata is admin-only and covers only the landing, family and detail pages | `WorkflowJobsControllerTest.registersOnlyTheNormalAdminJobPagesInManagementNavigation` |
| `WF-JOBS-UI-02` previews preserve exact inputs and a changed entity cannot run the pending selection | `WorkflowJobsControllerTest.subscriptionPreviewKeepsExactInputsServerSideAndBindsRunToSelectedEntity`; `fixedAssetPreviewAndRunUseOnlyTheSelectedAssetPreviewPairs` |
| `WF-JOBS-UI-03` administrator views render in the shared shell and viewers are denied | `WorkflowJobsViewsTest.administratorPagesRenderInSharedShellAndViewerIsForbidden`; `DistributionIT.workflowJobScreensRenderInSharedShellAndRejectViewer` |
| `WF-JOBS-UI-04` completed jobs cannot be recovered | `WorkflowJobsControllerTest.viewerCannotAccessJobScreensAndCompletedJobsCannotBeRecovered` |

## Subscription billing outcome reads

`SubscriptionBillingWorkflowService.searchSubscriptionBillingResults` exposes a bounded, administrator-only query for
one legal entity. It filters by an inclusive invoice-date range and inclusive `recordedAtOrBefore` instant, and returns
stable pages ordered by invoice date and preview ID. `INVOICED` rows include their posted Receivables invoice snapshot;
`NO_CHARGE` rows use the preview due date and carry no invoice. The read uses only Subscription and Receivables public
APIs to hydrate snapshots and never executes a billing job.

Workflow persists the immutable result-recorded instant from the controlled `subscriptionClock` in
`workflow_subscription_billing`. Migration `V23013__subscription_billing_result_recorded_at.sql` assigns existing
rows a cutover timestamp because the original result table did not retain the actual recording time; exact historical
result times before that migration cannot be reconstructed.

| Rule | Test evidence |
| --- | --- |
| `WF-SUB-BILL-OUTCOME-01` date and recorded-time bounds, immutable invoice/no-charge results, and stable bounded pages | `SubscriptionBillingWorkflowTest.searchesBillingOutcomesByDateAndRecordedCutoffWithoutRunningJobs` |
| `WF-SUB-BILL-OUTCOME-02` administrator and valid date/as-of bounds are required | `SubscriptionBillingWorkflowTest.billingOutcomeSearchRejectsUnauthorizedAndInvalidBounds` |

## Manufacturing WIP source links

`ProductionRunWorkflowService.issueComponents` issues each component through
Inventory, records the verified run through Manufacturing, then persists one
Workflow-owned `workflow_wip_source_event` for each exact issue movement line.
It asks Inventory to establish the corresponding WIP provenance link before
the shared `REQUIRED` transaction commits. The event, issue movement, run and
Inventory link therefore succeed or roll back together. Inventory remains the
owner of stock and of the linked-line return gate. Workflow does not write
Inventory or Manufacturing tables or post output costs itself; its output-report,
return and completion coordinators use the owners' public APIs.

The source event is unique per `(entity, issue movement, issue line)` and
retains the work order, production run and frozen material line identifiers.
An exact command retry resolves the same event IDs and does not add another
Inventory link or audit. Unknown or mismatched events fail closed, and ordinary
Inventory returns are rejected once a line is linked. Migration
`V23010__production_wip_source_events.sql` owns the durable Workflow records.

| Rule | Test evidence |
| --- | --- |
| `WF-MFG-WIP-SOURCE-01` each verified run line has one exact Workflow event and Inventory link | `ProductionRunWorkflowTest.issuesMultiBinSplitBatchesAndRecordsTheRunAtomically` |
| `WF-MFG-WIP-SOURCE-02` exact retries and concurrent runs reuse links; mismatches do not create provenance | `ProductionRunWorkflowTest.issuesMultiBinSplitBatchesAndRecordsTheRunAtomically`; `ProductionRunWorkflowTest.concurrentRunsSerializeWithoutDeadlockOrPartialEffects`; `ProductionRunWorkflowTest.changedReuseOfARequestKeyIsRejected` |
| `WF-MFG-WIP-SOURCE-03` Inventory or audit failure rolls back issue, run, event and link together | `ProductionRunWorkflowTest.participantFailuresRollBackEverything` |
| `WF-MFG-WIP-SOURCE-04` viewers and foreign-entity callers cannot resolve or authorize another entity's source event | `ProductionRunWorkflowTest.sourceVerifierScopesLinksAndDeniesUnauthorizedOrMismatchedEvidence` |
| `WF-MFG-WIP-SOURCE-05` a file-H2 restart preserves the link and return gate | `ProductionRunWipSourceRestartTest.sourceLinkSurvivesFileDatabaseRestartAndExactRetry` |

## Manufacturing WIP output-allocation authorization

Workflow persists one `workflow_wip_output_allocation_event` for each material allocation to an output-report line.
Each event retains the report request key and canonical parent fingerprint, output-line number and disposition, exact
source run and Inventory issue line, quantity, globally unique Workflow event ID and the accepted canonical allocation
hash. The event references—but does not replace—the original `workflow_wip_source_event`; Inventory's source-link
resolution therefore continues to report the original work-order, production-run and material-line provenance.
Inventory authorizes a production disposition only when the exact allocation event ID, source movement/line, kind and
request hash match. Source and allocation events share one transaction-locked global ID stream so an allocation
cannot collide with its source event or another entity's source event. Migration
`V23018__workflow_wip_output_allocation_events.sql` owns this evidence.

| Rule | Test evidence |
| --- | --- |
| `WF-MFG-WIP-ALLOC-01` event hashes match the published canonical vector and bind target, disposition, source and quantity | `ProductionRunWorkflowTest.outputAllocationHashMatchesPublishedCanonicalExample` |
| `WF-MFG-WIP-ALLOC-02` concurrent exact retries converge on one event set; changed request-key payloads are rejected | `ProductionRunWorkflowTest.outputAllocationEventsAuthorizeExactInventoryDispositionsAndReplay` |
| `WF-MFG-WIP-ALLOC-03` Inventory authorizes only the exact persisted event while original run/source provenance remains unchanged | `ProductionRunWorkflowTest.outputAllocationEventsAuthorizeExactInventoryDispositionsAndReplay` |
| `WF-MFG-WIP-ALLOC-04` entity isolation, file-H2 reload and migration upgrade preserve event identity | `ProductionRunWorkflowTest.outputAllocationEventsAuthorizeExactInventoryDispositionsAndReplay`; `ProductionRunWipSourceRestartTest.sourceLinkSurvivesFileDatabaseRestartAndExactRetry`; `ProductionRunWipSourceRestartTest.allocationMigrationUpgradesExistingWipSourcesAndKeepsEventIdsDistinct` |

## Atomic Manufacturing output-report orchestration

`OutputReportWorkflowService.recordOutputReport` accepts a complete report request,
destination bin and receipt date. One `REQUIRED` transaction locks the legal
entity, records stable Workflow allocation events, asks Inventory to allocate
each explicit source quantity in sorted source-line order, and passes the
verified event references to Manufacturing. Manufacturing persists the
immutable report and accepted material/operation values; Workflow then marks
the referenced operation-cost allocations with the report ID and posts the
good lines through `WorkflowFinishedOutputService`. Scrap and rework never
enter finished-goods stock, unallocated issue quantity remains WIP, and a
report with no good lines creates no receipt.

Migration `V23020__workflow_output_report_links.sql` binds the entity-local
request key and canonical Manufacturing fingerprint to the report ID, receipt
destination and date. The exact key retry returns the saved report and receipt
mapping without another effect; changed report content, destination or date is
rejected. Existing Inventory receipt links are not adopted, WIP returns are
outside this command, and posted receipts have no Workflow reversal or
compensation operation.

| Rule | Test evidence |
| --- | --- |
| Report, Inventory dispositions, Manufacturing cost marks, good-output receipt and Workflow link commit atomically | `OutputReportWorkflowServiceTest.postsGoodOutputAndReplaysTheDurableResultWithoutReversingTheReceipt` |
| Scrap/rework stay outside finished-goods stock, including reports with no good output | `OutputReportWorkflowServiceTest.reportWithoutGoodOutputLeavesAllOutputOutsideFinishedGoods` |
| Failure after receipt posting rolls back all owners and allows exact retry | `OutputReportWorkflowServiceTest.finishedReceiptAuditFailureRollsBackReportAllocationsAndInventory` |

## Accepted finished-output receipt posting

`WorkflowFinishedOutputService.postAcceptedOutput` consumes one immutable Manufacturing output-report ID and posts
all of its good lines into one active Inventory bin. It reads the event through `WorkOrderProductionService`, rejects
unavailable value or missing tracking evidence before creating any draft, and never derives a value from a BOM,
standard cost, or current stock valuation. Scrap and rework remain outside finished-goods stock, and an existing
Manufacturing receipt link is never adopted by a new Workflow posting.

Bulk and lot output keep one Inventory request line per stable accepted report line. Workflow rounds accepted total
value per base quantity to six-place unit cost and verifies Inventory's cent-rounded extension; if the value cannot
be represented safely, it rejects the event rather than inventing a split. Serial output sorts its captured serials,
allocates cents cumulatively with HALF_UP, and groups only serials whose resulting per-unit costs are equal. Workflow
preflights the complete request against Catalog, active storage, exact base-unit conversion and Inventory's 100-line
limit before drafting.

The event hash binds the report fingerprint, stable output-line-to-receipt-line associations, accepted values and
tracking identities, destination and date. One REQUIRED transaction covers receipt creation, posting, movement
verification, durable Workflow links and audit. Exact retries return the saved receipt and movement-line mappings
without another Inventory or audit effect; changed payloads and unmapped deterministic-reference collisions fail
closed. Workflow migration `V23019__finished_output_receipt_posting.sql` owns the posting and per-movement-line links;
Manufacturing reports remain immutable.

| Rule | Test evidence |
| --- | --- |
| `WF-MFG-FIN-OUTPUT-01` only accepted good lines post; unavailable value, missing tracking, existing receipt links and foreign/viewer calls fail before a draft | `WorkflowFinishedOutputPostingTest.preflightRejectsUnavailableOrAlreadyReceivedGoodOutput`; `WorkflowFinishedOutputPostingTest.deniesViewerAndForeignEntityRequests` |
| `WF-MFG-FIN-OUTPUT-02` bulk/lot extensions preserve accepted cents and source/base units; serial costs use cumulative cent allocation and retain each serial link | `WorkflowFinishedOutputPostingTest.postsBulkLotAndSerialOutputWithStableLineLinks`; `WorkflowFinishedOutputPostingTest.preservesSourceUnitWhileCostingExactBaseQuantity` |
| `WF-MFG-FIN-OUTPUT-03` exact retry returns the saved mapping; changed destination/date, unrepresentable totals, over-limit lines and reference collisions have no partial effects | `WorkflowFinishedOutputPostingTest.exactRetryReturnsPersistedLinksAndChangedRequestsConflict`; `WorkflowFinishedOutputPostingTest.rejectsUnrepresentableAndOverLimitOutputBeforeDraft`; `WorkflowFinishedOutputPostingTest.refusesAnUnmappedInventoryReferenceCollision` |
| `WF-MFG-FIN-OUTPUT-04` Inventory or audit failure rolls back the receipt, movement, mapping and audit together | `WorkflowFinishedOutputPostingTest.auditFailureRollsBackReceiptMovementAndWorkflowLinks` |
| `WF-MFG-FIN-OUTPUT-05` fresh, upgraded and restarted databases preserve the Workflow mapping schema | `WorkflowServiceRegistrationTest.canonicalApplicationRegistersWorkflowAndItsMigration` |

## Atomic production close and final WIP reconciliation

`ProductionCompletionWorkflowService.completeWorkOrder` is the Workflow-owned
terminal close; it invokes Manufacturing's existing `WorkOrderProductionService.complete`
only after a complete source, output, return and operation-cost reconciliation.
The public command uses one `REQUIRED` transaction and an entity-first lock order:
it locks the legal entity, locks each linked Inventory WIP source line in movement
and line order, then delegates the terminal work-order lock to Manufacturing.
Inventory, Manufacturing and Accounting remain owners of their own movements,
reports, cost allocations and posted WIP entries.

Workflow verifies each production run line against its original posted Inventory
issue line, then matches every immutable Manufacturing report input to its
Workflow allocation and Inventory disposition event. Return quantities, outcomes,
physical movements and source-cost deltas must match the same locked source stream.
Operation allocations must be active, posted and consumed exactly once by an
output report; zero-cost allocations still require a real report. Missing,
unconfirmed, duplicate or conflicting evidence fails before the completion state,
Workflow close row or audit can be written.

The close preserves the material equation
`source cost = reported production material + returned material + residual material`.
Good and scrap output release their reported values; rework remains in WIP, as do
residual material and operation-cost shares not assigned to a report line. The
ending WIP amount must equal both those retained values and the Workflow-posted
work-order balance. No implicit return, stock adjustment, variance calculation
or completion journal is created.

The entity-local request key is canonicalized and uniquely bound to one work order.
Exact retries return the immutable `workflow_production_completion` result, while
changed key reuse is rejected. New WIP returns and output reports cannot pass a
completed work order; Manufacturing continues to reject reversal of consumed or
completed operation confirmations. Migration
`V23024__workflow_production_completion.sql` owns the durable result.

| Rule | Test evidence |
| --- | --- |
| Material, returns, good/scrap/rework and residual WIP reconcile before completion | `OutputReportWorkflowServiceTest.completionReconcilesPendingReworkAndResidualMaterialBeforeManufacturingTransition`; `completionReconcilesRestockableAndNonrestockableReturns` |
| No output, no route, unconfirmed operations, and zero-minute/no-report cases fail without close effects | `OutputReportWorkflowServiceTest.completionRejectsMissingOutputAndUnroutedWorkOrdersWithoutEffects`; `zeroMinuteAndUnconfirmedOrdersRequireActualOutputBeforeClose`; `unconfirmedRoutedOperationRejectsCloseAfterARealOutputReport` |
| Conflicting durable report evidence fails closed before Manufacturing or accounting effects | `OutputReportWorkflowServiceTest.conflictingReportLinkEvidenceRejectsCloseWithoutEffects` |
| Exact retry, post-close write/reversal rejection, injected rollback and both output/close lock orders | `OutputReportWorkflowServiceTest.completionRetriesAreStableAndRejectNewReturnsAfterClose`; `completionAuditFailureRollsBackStateAndAllowsExactRetry`; `outputAndCompletionCommandsSerializeInBothOrders` |
| File-backed database restart preserves the completion result and Manufacturing state | `OutputReportWorkflowServiceTest.completionResultSurvivesApplicationAndDatabaseRestart` |

## Forward production genealogy reads

`ProductionGenealogyService.beginForwardTrace` follows one exact entity-owned lot
or serial identity through actual Manufacturing output allocations to the
Workflow-owned finished-output receipt links and Inventory movement lines. It
walks reachable output identities forward, so multi-level and converging paths
remain distinct and a depleted lot is still traceable from its immutable
movement history. Bulk roots are `UNTRACEABLE`; an identity with no Inventory
history at the cutoff is `UNAVAILABLE`; missing, inconsistent or bounded
source evidence is `INCOMPLETE`. `COMPLETE` with no links means the root was
verified and no reachable output was recorded.

The requested `asOf` cutoff is applied to Inventory's exact trace snapshot,
Manufacturing report/run recording times and Workflow output-posting times.
Those owner APIs retain independent read boundaries; the result does not claim
a globally consistent snapshot across modules. Workflow materializes the
bounded result in `workflow_production_genealogy_snapshot` and its link table
(`V23023__production_genealogy_snapshots.sql`), so page tokens are entity-bound,
stable after later writes and readable by a fresh application context. Pages
contain at most 100 links and are bounded to 1,000 pages (0–999); materialization
is capped at 10,000 output reports and links. Work-order state is captured at materialization
time. When one output-report line maps to multiple Inventory receipt lines,
the line-level input allocation is associated with each actual receipt line and
the snapshot reports `INCOMPLETE` rather than claiming per-receipt quantities.

| Rule | Test evidence |
| --- | --- |
| Multi-level trace retains actual run, issue/receipt lines, depleted lots, work-order state, bounded pages, cutoff and fresh-context reads | `OutputReportWorkflowServiceTest.tracesActualMultiLevelLotGenealogyWithStableBoundedPages` |
| Converging paths retain both inputs while expanding the shared downstream lot once | `OutputReportWorkflowServiceTest.preservesBothPathsWhenProductionInputsConverge` |
| Exact serial input follows its Inventory issue identity into the actual output posting | `OutputReportWorkflowServiceTest.tracesExactSerialInputThroughProductionAllocation` |
| Missing and bulk identities and unauthorized page reads do not masquerade as complete empty traces | `OutputReportWorkflowServiceTest.tracesActualMultiLevelLotGenealogyWithStableBoundedPages` |

## Quality recall owner-evidence provider

Workflow installs Quality's `QualityRecallEvidenceProvider` through the public
Quality API; the Workflow-to-Quality dependency is one-way. For an exact lot or
serial root and cutoff, the adapter reads the persisted Workflow genealogy,
opens an Inventory movement snapshot, and opens an independent Fulfillment
delivered-proof snapshot. It follows each distinct reachable traceable output
identity, retains root-identity delivery evidence, and maps only Fulfillment
records with a persisted `DELIVERED` proof into recall impacts. Shipment
confirmation without delivery proof is not a delivered impact.

Each owner retains its authorization, entity boundary, opaque paging token and
cutoff. The combined evidence is not a globally consistent cross-module
snapshot. Workflow does not query owner tables or write owner records; Quality
persists the returned immutable report. Valid rows survive a partial source
failure, but `INCOMPLETE`, `UNAVAILABLE` and `UNTRACEABLE` remain explicit and
cannot become a complete empty result. Conflicting identities, foreign page
metadata, cycles and page inconsistencies fail closed. Page reads are limited to
100 rows; aggregation retains at most 10,000 genealogy links, 100,000 Inventory
movement lines and 50,000 delivered-shipment proofs.

| Rule | Test evidence |
| --- | --- |
| Multi-page genealogy, Inventory and Fulfillment reads exhaust owner cursors; convergence preserves both paths and expands shared outputs once | `WorkflowRecallEvidenceProviderTest.preservesBothConvergingPathsAndExpandsTheSharedDownstreamIdentityOnce`; `exhaustsInventoryAndFulfillmentPagesUsingTheirIndependentSnapshotTokens` |
| Lot and serial movement/delivery identities, root delivery, confirmed-only shipments and cutoffs are exact | `WorkflowRecallEvidenceProviderTest.retainsRootDeliveryEvidenceWhenThereAreNoProductionOutputs`; `preservesSerialIdentityAcrossInventoryAndDeliveredEvidence`; `confirmationWithoutDeliveredProofIsNotARecallImpact`; `excludesDeliveryProofRecordedAfterTheRequestedCutoff` |
| Partial, unavailable and bulk evidence remains explicitly incomplete or untraceable | `WorkflowRecallEvidenceProviderTest.retainsPartialRowsAndReportsEachIncompleteOwnerSeparately`; `distinguishesUnavailableInventoryAndDeliverySourcesFromCompleteEmptyHistory`; `bulkDescendantsKeepAllRecallSourcesExplicitlyUntraceable` |
| Owner denials propagate and foreign-entity snapshots/pages fail closed at Workflow, Inventory and Fulfillment boundaries | `WorkflowRecallEvidenceProviderTest.propagatesOwnerDenialAndRejectsCrossEntitySnapshotMetadata`; `propagatesInventoryDenialBeforeOpeningFulfillmentEvidence`; `rejectsForeignInventoryPageMetadataBeforeOpeningFulfillmentEvidence`; `propagatesFulfillmentDenialAfterInventoryEvidenceHasBeenRead`; `rejectsForeignFulfillmentPageMetadata` |
| Actual Workflow and Inventory evidence persists in a Quality report and reloads after application restart | `OutputReportWorkflowServiceTest.qualityRecallCapturesRealProductionEvidenceAndSurvivesApplicationRestart` |

## Procurement receipt valuation and accrual posting

`PurchaseReceiptPostingWorkflowService.postReceipt` coordinates a same-entity
`RECORDED` Procurement receipt whose every line has `AVAILABLE` valuation in
the entity's functional currency. It reads Procurement's immutable matching
snapshot through the public API, converts source quantities with Catalog, and
posts one Inventory receipt and movement to the requested bin. It never uses a
current purchase-order price, an estimated cost, or an inferred zero.

The Workflow service holds the entity lock and runs with `REQUIRED` propagation.
It checks the Platform fiscal period and Accounting close overlay on every new
posting. If any source extension is positive, it also resolves the mapped
`INVENTORY` asset and `RECEIPT_ACCRUAL` liability roles before creating stock.
Each positive source line posts a balanced `Dr INVENTORY / Cr RECEIPT_ACCRUAL`
journal dated on the Procurement receipt date, with Accounting source type
`PROCUREMENT-RECEIPT` and source reference
`RECEIPT:<receiptId>:LINE:<lineNumber>`. Accounting journal references are `PRA`
plus the receipt ID and line number in uppercase base-36.

Catalog conversion must be exact at six base-unit decimal places and round-trip
to the captured source quantity. Workflow calculates per-base-unit cost as the
source extension divided by the converted base quantity, rounded to six places;
the unrounded product of base quantity and unit cost must exactly equal
Procurement's captured extension. A value that only matches after cent rounding
is rejected before an Inventory draft is created. For example, two `PACK` at EUR 12
each with six `EA` per `PACK` yield 12 `EA` at EUR 2 per `EA`, for EUR 24 total.
An explicitly `AVAILABLE` zero extension is retained as zero-cost stock with no
zero-amount journal; this has no financial effect and does not stand in for an
unavailable valuation.

`workflow_purchase_receipt_posting` and
`workflow_purchase_receipt_posting_line` store the immutable request hash and
line-level Procurement-to-Inventory-to-journal links in Workflow migration
`V23011__purchase_receipt_posting_links.sql`. The deterministic Inventory
reference is `PR` plus the Procurement receipt ID in uppercase base-36. Exact
retries return the stored result before checking posting periods; a changed
destination or source amount conflicts. A pre-existing Inventory draft with
that reference is a collision and is never adopted. Workflow does not query or
write Procurement, Inventory, Catalog, or Accounting tables directly.

| Rule | Test evidence |
| --- | --- |
| `WF-PURCHASE-RECEIPT-01` only recorded, available, functional-currency snapshots post, using exact Catalog conversion and receipt-time prices | `PurchaseReceiptPostingWorkflowTest.postsFourAtTenAndSixAtTwelveAsSeparateReceiptAccruals`; `convertsPackQuantityAndCostToCatalogBaseUnits`; `postsOneAccrualJournalForEachReceiptLine` |
| `WF-PURCHASE-RECEIPT-02` line journals use mapped roles and exact source extensions; explicit zero values create no zero journal | `PurchaseReceiptPostingWorkflowTest.postsOneAccrualJournalForEachReceiptLine`; `recordsExplicitZeroValuationWithoutCreatingAZeroJournal` |
| `WF-PURCHASE-RECEIPT-03` invalid valuation, unit precision, tracking, period, role, caller, or entity fails without partial effects | `PurchaseReceiptPostingWorkflowTest.rejectsInexactQuantityAndUnrepresentableUnitCostBeforeDraft`; `serialReceiptRequiresOneBaseUnitAndOneSupplierSerial`; `rejectsHeldAndUnavailableValuationWithoutEffects`; `rejectsClosedPlatformPeriodWithoutEffects`; `accountingCloseRollsBackInventoryDraftAndMovement`; `missingLedgerRoleMappingRejectsBeforeInventory`; `deniesViewerAndForeignEntityRequests` |
| `WF-PURCHASE-RECEIPT-04` participant failures roll back drafts, movement, journals, and links; unrelated matching drafts are not adopted | `PurchaseReceiptPostingWorkflowTest.draftCreationFailureRollsBackTheDraft`; `movementPostingFailureRollsBackTheMovement`; `journalPostingFailureRollsBackInventoryAndWorkflowLinks`; `refusesToAdoptAnUnrelatedInventoryDraftWithTheDeterministicReference` |
| `WF-PURCHASE-RECEIPT-05` exact retries, changed payload/bin conflicts, concurrency, and file-H2 reload preserve one result | `PurchaseReceiptPostingWorkflowTest.exactRetrySurvivesContextReloadAndChangedBinConflicts`; `changedSourceAmountConflictsWithPersistedRequestHash`; `concurrentExactRequestsConvergeOnOnePosting`; `WorkflowServiceRegistrationTest.canonicalApplicationRegistersWorkflowAndItsMigration` |