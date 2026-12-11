# Logistics handoff

AI-generated educational example. Not production software.

Contract proposal: [contracts.md](contracts.md). Owner review/merge acceptance is
pending; no acceptance or integration SHA is invented. Existing implementation
base is 16edff5a74faaed8de5af7254879f4acc808d6e3. Review inventory retry correction
before dependent workflow changes. No root wiring, migrations or UI changes
requested by this correction. Reserved migration ranges are in contracts.md.

QA INV-IDEM-01: simultaneous postReceipt calls and a subsequent retry must return
one event and preserve quantity 10, cost 400.00, one movement and one FIFO layer.
Existing cancelled-receipt rejection and viewer permission checks remain.

Java 25 focused clean verify passed. Inventory coverage: 82.08% line (1063 covered,
232 missed), 57.08% branch (270 covered, 203 missed). Branch and business targets
are not met. No claim of READY_FOR_REVIEW for the full assigned scope.

Pending owner integration: physical procurement receipt and AP references,
partial reservation consumption with immutable sales-line ownership, stock/journal
atomicity, return cost genealogy and mandatory numerical posting scenario.

## Follow-up verification queue

Additional branch work (not yet a release claim): issue retry selection identity,
inactive-storage allocation eligibility, concurrent reservation conservation,
concurrent purchasing receipt retry and explicit pending-accounting labels on
Fulfillment pages. Targeted inventory verify passes (12 tests); full reactor
verification is running with Java 25. No owner acceptance of the proposed APIs
or integration results is claimed.

Review order: inventory retry/eligibility behavior first, procurement receipt test
second, fulfillment labels third, then owner-mediated Workflow implementation.
Core registration already exists in this base. UI needs to apply the shared shell
when the presentation handoff is available; these changes preserve current feature
markup. Finance/Integration must execute the spec 00 numerical case against real
journal orchestration before the scope can become READY_FOR_REVIEW.

Newly observed follow-up: receiveReturn currently rounds each returned quantity
against the six-place issue unit cost. For fractional-cent unit costs, repeated
partial returns may restore more value than the original issue extended cost.
Add cumulative original-line value allocation and a 3-unit / EUR 0.02 regression;
retain exact original cost for all returns combined, including scrap disposition.
Stock search empty reorder rows are appended only to page zero; review pagination
of zero-stock reorder points as another incomplete inventory read slice.

Core/QA release-gate request: existing DistributionIT.verifyCoverage measures
app/platform/foundation/CRM/catalog/pricing/accounting/sales; inventory, procurement
and fulfillment are not included in its overall or per-business gates. Passing the
current reactor cannot establish those modules meet spec 00 thresholds. Add these
modules through owner review once coverage is sufficient; do not lower targets.
