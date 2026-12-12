# Assets

AI-generated educational example. Not production software.

## Included slice

`erp-assets` owns an entity-scoped operational asset register linked to active Catalog SKUs, same-entity cost-center transfers, effective-dated estimate revisions, impairment previews, maintenance source references, monthly depreciation previews, month-end disposal estimates, asset-register preview close, and a current-assignment cost-center report. Asset screens are server-rendered at `/assets` using the shared Platform shell/fragments.

The fixed-asset posting path is intentionally unavailable. Every asset carries `NOT_POSTED`; accepted depreciation/impairment previews remain `APPROVED_PREVIEW`, and disposal gain/loss is an estimate only. Finance/Accounting has no dedicated fixed-asset, accumulated-depreciation, impairment or disposal gain/loss roles; the module neither maps these to generic inventory/expense accounts nor writes Accounting tables. The API proposal remains subject to Finance/Core/Integration acceptance.

## Rules and test traceability

| Rule | Deterministic behavior | Test evidence |
| --- | --- | --- |
| AST-001 Entity and role isolation | All commands and financial views are administrator-only and entity-scoped. Catalog SKU is resolved through `CatalogService`; cost centers through Accounting's public API. | `validatesCatalogEntityCurrencyAmountsAndRoleBoundaries`, `assetRegisterRendersForAdminAndHidesFinancialDataFromViewer` |
| AST-002 Acquisition draft | Active same-entity SKU required; SERIAL policy requires a serial reference; exact nonnegative residual cannot exceed positive acquisition cost. No acquisition journal. | `straightLinePartialPeriodRoundingAndFinalResidualAreExact`, `validatesCatalogEntityCurrencyAmountsAndRoleBoundaries` |
| AST-003 Depreciation period | Monthly inclusive period; previews must be sequential, no gaps/duplicates, and the previous preview must be approved. A preview is idempotent by exact key/asset/period. | `straightLinePartialPeriodRoundingAndFinalResidualAreExact` |
| AST-004 Straight-line | Monthly basis = remaining depreciable carrying value / remaining months; prorate by service days / month days; round HALF_UP to cents; final life period true-ups exactly to residual. | `straightLinePartialPeriodRoundingAndFinalResidualAreExact` |
| AST-005 Declining balance | Monthly basis = opening carrying value × annual percentage / 1200; prorate partial periods and HALF_UP round to cents; floor at residual; final life period true-ups. | `decliningBalanceImpairmentTransfersMaintenanceDisposalAndCloseAreNonPosting` |
| AST-006 Estimate changes | Residual/life/method changes are effective-dated and prospective; already generated previews are immutable. | `decliningBalanceImpairmentTransfersMaintenanceDisposalAndCloseAreNonPosting` |
| AST-007 Impairment | Positive impairment preview is capped so carrying value cannot fall below effective residual; approval changes future register calculations only. | `decliningBalanceImpairmentTransfersMaintenanceDisposalAndCloseAreNonPosting` |
| AST-008 Transfers and maintenance | Transfers remain within the entity and use active Accounting cost centers; maintenance stores a Payables source reference rather than a second expense. | `decliningBalanceImpairmentTransfersMaintenanceDisposalAndCloseAreNonPosting` |
| AST-009 Disposal | Disposal is at month-end after an approved depreciation preview for that month; the estimate is proceeds − closing carrying value; no later depreciation is allowed. | `decliningBalanceImpairmentTransfersMaintenanceDisposalAndCloseAreNonPosting` |
| AST-010 Register close | All eligible assets need an approved monthly preview; the `CLOSED_PREVIEW` lock is Assets-only and never closes Accounting. | `decliningBalanceImpairmentTransfersMaintenanceDisposalAndCloseAreNonPosting` |
| AST-011 Register summary and screens | Summary is a register estimate, not a balance-sheet reconciliation; admin page renders from the shared shell. | `decliningBalanceImpairmentTransfersMaintenanceDisposalAndCloseAreNonPosting`, `assetRegisterRendersForAdminAndHidesFinancialDataFromViewer` |
| AST-012 Cost-center register report | Groups current non-disposed assignments, includes and counts drafts, sums approved non-posting depreciation/impairment, and isolates entity and administrator access. | `costCenterReportFollowsCurrentAssignmentAndExcludesDisposedAndOtherEntityAssets`, `assetRegisterRendersForAdminAndHidesFinancialDataFromViewer` |

## Formulas and examples

- All monetary amounts use the legal entity functional currency, exact `DECIMAL(19,2)`, and no FX conversion. Useful life is 1–600 months. Residual value is nonnegative and cannot exceed original cost.
- Straight-line monthly base is `(opening carrying value − residual value) / remaining useful life months`. Period depreciation is `roundHalfUp(monthly base × service days / calendar days in period, 2)`, capped at `opening carrying value − residual`. The final useful-life period adjusts to the exact remaining depreciable balance so accumulated depreciation ends exactly at residual.
- Declining balance annual rate is an explicit percentage (0–100%). Period depreciation is `roundHalfUp(opening carrying value × annual rate / 1200 × service days / calendar days in period, 2)`, capped at the residual floor; the final useful-life period also true-ups to residual.
- Partial periods count inclusive service dates from the later of in-service date and month start through the earlier of month end and useful-life end. Example: cost EUR 1,200.00, residual EUR 120.00, 12 months, in service 2028-01-15: January service is 17/31 days, so `roundHalfUp(90.00 × 17 / 31, 2) = EUR 49.35`. Later periods use the remaining depreciable balance / remaining months; the final period closes at exactly EUR 120.00 residual.
- Example declining balance: opening EUR 2,000.00 × 24% / 12 = EUR 40.00 for a full first month. A EUR 100.00 approved impairment effective at a later month start reduces the next preview basis prospectively; it is a separate preview and not an expense journal.
- The cost-center report groups each non-disposed asset by its current assignment (with a separate unassigned bucket), includes drafts in acquisition cost and draft count, and excludes disposed assets. Estimated carrying value is `acquisition cost − approved depreciation − approved impairment`; transfer history is not used to restate prior assignments. For example, a EUR 2,000.00 asset with EUR 40.00 accepted depreciation and EUR 100.00 accepted impairment reports EUR 1,860.00 at its current center. Every value is a register estimate in entity functional currency and remains `NOT_POSTED`.
- Disposal is month-end only, requires an approved same-month depreciation preview, records `estimatedGainLoss = proceeds − closingCarryingValue`, and stops future depreciation. Example: proceeds EUR 1,000.00 less EUR 1,822.80 carrying value = EUR -822.80 estimated loss. No derecognition journal or cash receipt is posted.
- `APPROVED_PREVIEW` means accepted for Assets register calculations only; it is not accounting approval, a fixed-asset ledger entry, or period-close approval. `CLOSED_PREVIEW` does not close an Accounting fiscal period.

## Operator guide and limitations

Open `/assets` after selecting a legal entity. Administrators can review the current register by cost center; this report is not a ledger reconciliation. Register an active Catalog SKU draft with an approved-source reference, enter an in-service date, then preview and accept each month in sequence. Estimate revisions are prospective; impairment is separately accepted; cost-center transfer validates the Accounting cost-center list; maintenance logs reference Payables; disposal is available after the month-end depreciation preview; register close requires every eligible preview.

The current slice does not verify Payables source approvals, create/verify fixed-asset account mappings, post capitalization/depreciation/impairment/disposal journals, reconcile to the general ledger, or implement intercompany transfers. It deliberately does not extend Accounting-owned `AccountRole`; Finance/Core must confirm roles and Workflow transaction/source-key semantics first. `AssetStatus.IN_SERVICE` is operational state only and the persisted ledger boundary remains `NOT_POSTED`.

Migration `V19001` is append-only in the Assets-reserved `V19001`–`V19999` range. The integrated head is `V22001`; upgrade ordering requires Core/Integration coordination. Fresh module tests exercise the core, Catalog, Accounting and Assets migrations. Out-of-order migration is not enabled.

The Assets API and fixed-asset role request are recorded in `docs/agents/operations/handoff.md`. Navigation remains UI-owned; the feature template uses shared Platform fragments without duplicating the shell. Verification commands are recorded in `docs/agents/operations/status.md`.