<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Restricted quotation-loader contract — PROPOSED

AI-generated educational example. Not production software.

- **Work package:** KS-REQ0002-09 / issue #832. Parent epic #819; REQ-0002-R12 and R14.
- **Status:** **PROPOSED, documentation only.** No application code, API, migration, or seed data is added. Request an exact-blob review from Integration after merge.
- **Evidence baseline:** `origin/master` `8da8e2ab`; requirement and current Quotations and Demo Data contracts were reviewed at this revision.

## Decision

Keep the ordinary `QuotationService` and quotation web routes unchanged. Add a dedicated loader-facing contract in `org.kitchensink.erp.quotations.loader`, qualified-exported only to the existing Demo Data JPMS module `org.kitchensink.erp.demodata`. The implementation remains in Quotations' non-exported internal package. Inject the loader service only into `JdbcDemoDataService`; `QuotationController` continues to use only `QuotationService`, and there is no HTTP route for as-of operations.

The loader-facing service checks `Actor.Role.ADMIN` and the actor's access to the supplied entity on every operation. This check is required even though `DemoDataService.seed` is administrator-only: callers cannot make the privileged path safe by passing an actor supplied by a controller, and the loader API must fail closed for any non-administrator. The qualified export prevents other named modules from depending on the as-of API; JPMS does not restrict classes inside Quotations itself, so keep `QuotationController` wired only to `QuotationService` and test that no handler exposes loader operations. It adds no reverse Quotations-to-Demo-Data dependency.

## Proposed API and date semantics

Illustrative signatures only; they belong in the qualified-exported loader package and are not implemented:

```java
public interface QuotationLoaderService {
    long createQuoteAsOf(Actor actor, long entityId, String reference, long accountId,
                         LocalDate createdOn, LocalDate validThrough, long priceBookId,
                         String countryCode, String selectedAlternative,
                         List<QuotationLineRequest> lines);

    int reviseQuoteAsOf(Actor actor, long entityId, long quoteId, LocalDate businessDate,
                        LocalDate validThrough, long priceBookId, String countryCode,
                        String selectedAlternative, List<QuotationLineRequest> lines);

    void submitRevisionAsOf(Actor actor, long entityId, long quoteId, int revisionNumber,
                            LocalDate businessDate);
    void approveRevisionAsOf(Actor actor, long entityId, long quoteId, int revisionNumber,
                             LocalDate businessDate, String note);
    void rejectRevisionAsOf(Actor actor, long entityId, long quoteId, int revisionNumber,
                            LocalDate businessDate, String reason);
    void acceptRevisionAsOf(Actor actor, long entityId, long quoteId, int revisionNumber,
                            LocalDate businessDate, String alternativeCode,
                            List<Integer> selectedOptionalLineNumbers);
}
```

- `createdOn` is the quotation's business creation date. `validThrough` remains the existing revision-level, inclusive validity date; it is not the time the row was inserted.
- Each initial or revised DRAFT history event uses its supplied creation/business date. Every subsequent status event stores its supplied `businessDate`. Dates for one quotation are on or after its creation, nondecreasing in history order, and no later than the Demo Data run's `referenceDate`; REQ-0002-R2 requires the loader to reject a future reference date. `validThrough` may be later than that end date, as allowed for due/validity dates by REQ-0002-R2.
- Date-dependent state rules are evaluated against the supplied business date: submit and approve require `validThrough` to include that date; approval still requires approved CRM credit and the existing discount/margin rule; reject still requires SUBMITTED; expiration still requires an APPROVED revision and a date after `validThrough`; acceptance still requires the current APPROVED revision and an unexpired validity date. No direct status setter, raw history insert, skipped transition, or historical cancellation behavior is introduced.
- Ordinary `QuotationService` calls keep their existing current-date behavior and signatures. The loader path reuses the same entity/customer checks, reference normalization and uniqueness, line and pricing snapshots, revision locking, transaction, status guards, and audit calls; only the business date used by the loader path is explicit.

## Business dates and real audit time

The current `quotation_quote.created_at`, `quotation_revision.changed_at`, `quotation_history.changed_at`, and Platform audit `occurred_at` are actual instants. They remain the real time the loader performs each operation; the loader must never backdate them. Add separate business-date values so a past-dated quote does not falsify who did what and when:

- `quotation_quote.created_on DATE` and a corresponding optional `Quotation.createdOn` read value record the business creation date.
- `quotation_history.business_date DATE` and a corresponding optional `QuotationHistory.businessDate` read value record the business date of each status event.
- Keep `QuotationRevision.validThrough` as the existing `LocalDate`; do not reinterpret or replace it with a timestamp.

Append a Quotations migration at the next unused version in its `V08001`–`V08999` block. The current integrated migrations are `V08001` and `V08002`, so the proposed filename is `V08003__quotation_loader_business_dates.sql`; recheck before implementation. Add nullable date columns without backfilling from timestamps: existing rows have no established business-date value, and guessing one from an instant would invent history. New ordinary operations populate these fields from `LocalDate.now(clock)` without changing their current-date validation or state behavior; loader operations write their explicit business dates. Keep existing timestamp defaults and audit recording unchanged.

## Validation, stable references, and retries

Quotation references are supplied by the caller and unique within an entity; the existing quotation API does not allocate them from a number series. The loader uses its stable fixture references through this same path and does not add another numbering mechanism. Existing reference validation and duplicate-reference rejection remain unchanged.

`DemoDataService.seed` serializes the load but runs each named part in its own transaction. A part's data and completion status commit together; the completed manifest is written only after every part has committed. If the quotation part fails, its quotation writes roll back with that part. If a later part fails, already committed quotations remain, and repeating the load with the same version, profile, and reference date resumes by skipping completed parts. Preserve completed-load retry behavior: an identical completed seed retry returns the manifest without recreating data. Do not make a duplicate quotation reference silently succeed or add a competing per-quote retry rule.

## Module registration and test contract

`erp-demo-data` already requires `org.kitchensink.erp.quotations` in `module-info.java`, and `docs/module-dependencies.md` already records the allowed `demo-data -> quotations` edge. Add only the qualified export from Quotations to `org.kitchensink.erp.demodata`; do not add `requires org.kitchensink.erp.demodata` to Quotations, change the existing dependency map, expose the loader package to `erp-app`, or let Demo Data write `quotation_*` tables.

Required verification when implemented:

- Module-path checks prove Demo Data can compile against the loader package while unrelated modules cannot import it; verify no quotation MVC mapping or ordinary controller injection exposes loader operations.
- Service tests prove a non-admin receives `SecurityException` before any quote, revision, history, or audit mutation, and an administrator is still entity-scoped.
- Fixed-clock tests read back `createdOn`, `validThrough`, and ordered history `businessDate` values for past-dated create, revise, submit, approve/reject, expire, and accept paths. Verify real `createdAt`, `changedAt`, and audit instants equal the actual clock time, not the supplied historical dates.
- Boundary tests cover valid-through inclusive acceptance, expiration only after validity, nondecreasing history dates, no quote/status business date after the run reference date, existing quote validation, and entity-scoped duplicate references.
- Demo Data tests prove an identical completed seed retry adds no quotations, a failed quotation-part transaction leaves no partial quotation history, and a later-part failure preserves committed quotations for same-parameter resume. Existing ordinary API/controller tests continue to pass without date overrides.

## References

- `specs/requirements/REQ-0002-realistic-demo-data.md` (R2, R12, R14)
- `specs/08-quotations.md` and `specs/25-demo-data.md`
- `erp-quotations/src/main/java/org/kitchensink/erp/quotations/api/QuotationService.java`
- `erp-quotations/src/main/java/org/kitchensink/erp/quotations/api/Quotation.java`, `QuotationRevision.java`, and `QuotationHistory.java`
- `erp-quotations/src/main/java/org/kitchensink/erp/quotations/internal/JdbcQuotationService.java`
- `erp-quotations/src/main/resources/META-INF/kitchensink/quotations/db/migration/V08001__quotation_revisions_and_acceptance.sql`
- `erp-demo-data/src/main/java/org/kitchensink/erp/demodata/api/DemoDataService.java` and `internal/JdbcDemoDataService.java`
- `erp-demo-data/src/main/java/module-info.java` and `erp-quotations/src/main/java/module-info.java`
- `docs/module-dependencies.md`

## Correction after Integration review (KS-REQ0002-12 / issue #870)

This append-only correction resolves the Integration `REVISE` decision on issue #832 for the original contract blob `182e14e45b1657f7d717457bbb610d532b8c6fa6`, reviewed against `origin/master` `b3a7198c89ea71a0dee550ec8980c08090a429c6`. It supersedes any conflicting loader date or expiry wording above. This remains a proposed contract; no loader API or application behavior is implemented by this document.

### Loader business-date rules

- The loader creates a quote with `createdOn` and revises it with `businessDate`. On create, `validThrough >= createdOn`; on revise, `validThrough >= businessDate`. Both comparisons are inclusive. These rules allow a historical quote to have a validity date before today's date without weakening ordinary `QuotationService` creation and revision behavior.
- Price every initial or revised alternative as of the quote's business date: use `createdOn` for `createQuoteAsOf` and `businessDate` for `reviseQuoteAsOf`. This date selects the effective price book, tax rule and FX inputs and is reflected in the stored line snapshots; do not substitute `LocalDate.now(clock)`. Include a past-dated quote whose tax rule changed after its business date and verify that the historical rule and resulting snapshots are used.
- The date list covers create, revise, submit, approve, reject, accept and expire. Each status operation evaluates its date-dependent rules against its supplied `businessDate`, and records that date on the corresponding history event. The quotation service rejects a supplied `createdOn` or loader `businessDate` later than `LocalDate.now(clock)`; the Demo Data loader separately enforces that quote creation, revision and status dates do not exceed the run's `referenceDate`. The service does not receive the run end date. `validThrough` may be later than `referenceDate`, as allowed by REQ-0002-R2.
- Business dates begin on or after `createdOn` and are nondecreasing in history order. A previous history row with `business_date IS NULL` (created before `V08003`) supplies no lower bound; otherwise the next event cannot predate that row's business date.

### One expiry path

Do not add `expireRevisionAsOf` to `QuotationLoaderService`. The loader uses the existing `QuotationService.expireRevision(actor, entityId, quoteId, revisionNumber, businessDate)` operation, which already accepts the explicit date, requires the current APPROVED revision and a date after `validThrough`, and has no separate `LocalDate.now(clock)` check today. The shared expiry operation must enforce the service-level upper bound `businessDate <= LocalDate.now(clock)` and persist the supplied date as the expiry history row's `business_date`. The loader and ordinary callers therefore share one expiry path and one date rule; do not create a second variant.

### Compatibility and required verification

- Adding `createdOn` to `Quotation` and `businessDate` to `QuotationHistory` changes two record-construction call sites, both in `JdbcQuotationService`; update those calls and the public record Javadocs when implementing the proposal.
- `created_at`, `changed_at` and Platform audit `occurred_at` use database `CURRENT_TIMESTAMP`, not the injected business-date `Clock`. Tests capture real start/end `Instant`s around the operation and assert those persisted instants fall within that window; with deliberately historical inputs, also verify the timestamps are not backdated to the business dates. Do not assert equality with the injected `Clock`.
- Tests cover past-dated create and revise with the inclusive `validThrough` bounds, effective historical pricing (including a tax-rule change after the quote date), and the persisted selected alternative and line snapshots. Exercise submit, approve, reject, accept and expire with explicit business dates; verify each history date, ordered-date validation including a pre-`V08003` `NULL`, the `LocalDate.now(clock)` service bound, and the loader's separate `referenceDate` bound.
- Loader tests prove actor-role, entity and customer checks plus reference normalization/uniqueness match `createQuote`; compare `selectedAlternative` and line-request behavior with the ordinary create/revise path. Keep the existing no-side-effect authorization, repeat-load/rollback, ordinary API and controller regression checks.

## Correction after Integration REVISE (KS-REQ0002-16 / issue #1159)

This append-only correction resolves the two compatibility findings in Integration's REVISE decision for issue #882 (recorded in [the #832 comment](https://github.com/kabutz/kitchensink/issues/832#issuecomment-7881276041)) on the exact proposal blob `eaad23158860c270c1d3c06c41a9eda98f896cda`, verified at `origin/master` `1f7874464a46c273180236684e2effcb5e74ed08`. It supersedes conflicting Pricing and expiry-compatibility wording above. The loader remains proposed; no loader API or application behavior is declared available.

### Historical Pricing scope

- The loader selects the explicit current `priceBookId` supplied by its caller. `PricingPriceBook` has no effective-date fields, and `businessDate` does not select historical price-book contents, item prices, markup or volume tiers. It selects only the date-ranged Pricing inputs used for the quote: account contract prices, promotions/coupons and tax rules.
- The current quotation path sets `PricingQuoteRequest.targetCurrency` to the selected book's currency, so Pricing applies no FX conversion for that path. Do not claim that `businessDate` selects historical FX or that the loader performs cross-currency pricing; any future explicit cross-currency request requires its own contract.
- The historical-pricing regression fixture must include a date-effective contract price or promotion, in addition to a tax rule that changed after the quote business date. Verify the business date selects those effective inputs and that the resulting quotation snapshots preserve the selected result.

### Shared expiry bound and compatibility

- The shared `QuotationService.expireRevision` operation must reject `businessDate > LocalDate.now(clock)` while still requiring an approved current revision and a date after `validThrough`. Persist the supplied business date as the expiry history date. This is an intentional shared behavior change: ordinary `QuotationService` and `QuotationController` signatures and normal current-date use remain unchanged, but their explicit future-dated expiry requests, which the current service accepts, will be rejected.
- `QuotationServiceTest.discountMarginApprovalExpiryAndRevisionBoundaries` currently succeeds by expiring at `TODAY.plusDays(1)` while its clock is fixed at `TODAY`. Revise the successful case so the expiry date is after `validThrough` and no later than the service clock's current date; add a separate assertion that `TODAY.plusDays(1)` is rejected while the clock remains at `TODAY`. Ordinary API/controller regression coverage should distinguish this intended stricter date bound from unchanged signatures and current-date behavior; do not claim every existing test remains unchanged.

## Correction after Integration REVISE (KS-REQ0002-22 / issue #1200)

This append-only correction resolves the remaining compatibility finding in Integration's REVISE decision on issue #1174, reviewed against proposal blob `1cde0752af5a4cb540274c3338790d1012d826e0`. The loader remains proposed; no loader API or application behavior is implemented.

### Future-expiry cancellation fixture

- The shared expiry upper bound also affects `QuotationServiceTest.cancellationWithdrawsEveryEligibleCurrentStateAndExactRetryIsAtomic`. Its `EXPIRED` fixture creates a revision valid through `TODAY`, then expires it at `TODAY.plusDays(1)` while `TEST_CLOCK` remains fixed at `TODAY`. Advance `TEST_CLOCK` to the expiry date before expiring this fixture, so the date remains after `validThrough` and no later than `LocalDate.now(clock)`; expect cancellation to use the advanced clock date for this iteration. Retain the separate assertion that a future expiry date is rejected when the clock remains at `TODAY`.

## Correction after Integration re-review (KS-REQ0002-33 / issue #1381)

This append-only correction resolves Integration's two findings on issue #1325 for proposal blob `9132ec2fa6f4ec260a462d05e61da52069c30957`, reviewed against `origin/master` `34d92f4d4616b97c6ccb48b560ea27b567ad039c`. The loader remains proposed; no loader API or application behavior is implemented.

- Use the existing `QuotationService.expireRevision(..., businessDate)` as the only expiry operation; `expireRevisionAsOf` is removed from the illustrative loader API.
- `DemoDataService.seed` runs each part in its own transaction and writes the completed manifest only after every part commits. A failed quotation part rolls back its own writes; if a later part fails, committed quotations remain for same-version/profile/reference-date resume. Verify part rollback and later-part resume rather than whole-seed rollback.
- Owner decision: an Operations review is not required; the Integration review is the requested gate.