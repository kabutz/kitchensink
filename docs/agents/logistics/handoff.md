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
