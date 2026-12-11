# QA Handoff

Updated: 2026-12-11

- Recipient: Accounting, Fulfillment and Integration owners.
- Reviewed base: `e36e7fc7a08950968801530bd27a6e5d7969750c`; Accounting implementation: `cb68ef9f2c96371269805aec4f92b89fb4fe245f`; Fulfillment implementation: `16edff5a74faaed8de5af7254879f4acc808d6e3`.
- Passing QA test commits: `909de54` (`FulfillmentQaPackingBoundaryTest.splitParcelsCannotExceedPickedQuantityByOneMicroUnit`) and `e09c425` (`AccountingQaEntityIsolationTest.journalCannotUseAnotherEntityAccount`). No failing reproduction commit exists.
- Accounting rule/evidence: `specs/05-accounting.md` § Business invariants and mandatory tests requires period and entity segregation. The balanced mixed-entity journal is rejected with the account-ownership error, entity 1 journal and line counts remain unchanged, and the foreign account remains visible only under its owning entity.
- Accounting verification: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-accounting -am -Dtest=AccountingQaEntityIsolationTest -Dsurefire.failIfNoSpecifiedTests=false test` passed 1/1; `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-accounting -am verify` passed all 11 Accounting tests, 0 failures/errors/skips.
- Fulfillment rule/evidence: `specs/10-fulfillment.md` § Business invariants and mandatory tests requires quantity limits and partial shipments. The test allocates one fully picked unit as two half-unit parcel lines, rejects the next `0.000001` for the expected reason, then reloads the shipment and confirms the persisted total remains one.
- Fulfillment verification: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-fulfillment -am -Dtest=FulfillmentQaPackingBoundaryTest -Dsurefire.failIfNoSpecifiedTests=false test` passed 1/1; the pre-continuation Java 25 `clean verify` passed 156 tests (145 Surefire, 11 Failsafe), 0 failures/errors/skips.
- Findings/owner fixes: no confirmed or suspected defect, no QA ID, no developer fix SHA awaiting verification, and no module-owner defect handoff is needed.
- Integration follow-up: no `docs/acceptance-matrix.md` was found. Please map the ten spec-26 scenarios to executed acceptance tests and identify gaps; the 11 passing `DistributionIT` test methods do not alone establish full scenario coverage.
- Status-document follow-up: `docs/implementation-status.md` still says Prompt 10/Fulfillment is the next module backlog despite the committed module and successful full reactor run. Integration/Core should reconcile that record; QA did not edit it.
- No root/app wiring, migration, API contract, UI contract or dependency request. Fulfillment migration range remains `V10001–V10999`.
- Review order: merge the two passing test commits independently, followed by the QA report-only commit; there are no intentionally failing tests to pair with a fix.
