<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Restricted quotation-loader contract — PROPOSED

AI-generated educational example. Not production software.

- **Work package:** KS-REQ0002-09 / issue #832. Parent epic #819; REQ-0002-R12 and R14.
- **Status:** **PROPOSED, documentation only.** No application code, API, migration, or seed data is added. Request exact-blob reviews from Integration and Operations after merge.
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
    void expireRevisionAsOf(Actor actor, long entityId, long quoteId, int revisionNumber,
                            LocalDate businessDate);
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

`DemoDataService.seed` already serializes the whole load, writes the manifest in the same transaction, and returns the completed manifest for an identical version/profile/reference-date retry. Preserve that repeat-load behavior. Do not make a duplicate quotation reference silently succeed or add a competing per-quote retry rule; a failed seed transaction rolls back its quote writes, and a completed exact seed retry returns before recreating them.

## Module registration and test contract

`erp-demo-data` already requires `org.kitchensink.erp.quotations` in `module-info.java`, and `docs/module-dependencies.md` already records the allowed `demo-data -> quotations` edge. Add only the qualified export from Quotations to `org.kitchensink.erp.demodata`; do not add `requires org.kitchensink.erp.demodata` to Quotations, change the existing dependency map, expose the loader package to `erp-app`, or let Demo Data write `quotation_*` tables.

Required verification when implemented:

- Module-path checks prove Demo Data can compile against the loader package while unrelated modules cannot import it; verify no quotation MVC mapping or ordinary controller injection exposes loader operations.
- Service tests prove a non-admin receives `SecurityException` before any quote, revision, history, or audit mutation, and an administrator is still entity-scoped.
- Fixed-clock tests read back `createdOn`, `validThrough`, and ordered history `businessDate` values for past-dated create, revise, submit, approve/reject, expire, and accept paths. Verify real `createdAt`, `changedAt`, and audit instants equal the actual clock time, not the supplied historical dates.
- Boundary tests cover valid-through inclusive acceptance, expiration only after validity, nondecreasing history dates, no quote/status business date after the run reference date, existing quote validation, and entity-scoped duplicate references.
- Demo Data tests prove an identical completed seed retry adds no quotations and a failed transaction leaves no partial quotation history. Existing ordinary API/controller tests continue to pass without date overrides.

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