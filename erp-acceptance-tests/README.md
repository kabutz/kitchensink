<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Packaged acceptance tests

AI-generated educational example. Not production software.

`erp-acceptance-tests` is an Integration-owned Maven module. It verifies the
assembled application as an ordinary named-module distribution rather than
using only the test classpath. `DistributionIT` launches the package on the
module path, starts a loopback HTTP server, exercises session/CSRF behavior,
and checks persisted results across application restarts. Its temporary H2
files are isolated under test output; it must never use the default
`data/kitchensink` database.

## Run the packaged suite

From the repository root, use `verify` so Maven runs the Failsafe integration
tests after packaging:

```sh
./mvnw -B -pl erp-acceptance-tests -am verify
```

On Windows, run `mvnw.cmd -B -pl erp-acceptance-tests -am verify`. For a
release or full baseline check, run the unfiltered root command instead:

```sh
./mvnw -B clean verify
```

To isolate one Failsafe case while investigating a failure, use its exact test
method name with `-Dit.test=DistributionIT#methodName` and keep the full
unfiltered result separate. A targeted pass is not evidence that the whole
packaged suite or root gate passed. Do not use test-skip flags or delete test
reports to conceal a failure.

## Distribution and reports

The app and runtime dependency jars are assembled under
`erp-app/target/distribution/lib`; `scripts/run.sh` and `scripts/run.cmd` use
that same flat module path. The app binds to `127.0.0.1` by default. The
acceptance harness uses disposable data and does not change module migrations
or the developer's local H2 file.

## Selected boundary coverage

These source-level examples show what the suite exercises; method names are
not evidence that a particular revision passed. Use the acceptance matrix for
the exact tested revisions, results, and remaining scenario gaps.

| Boundary | Existing regression | Scope limit |
| --- | --- | --- |
| Local persona, CSRF, entity access, and restart | `DistributionIT.localWorkflowPersistsAcrossRestart`; `DistributionIT.platformEntityIsolationPersistsAcrossRetryAndRestart` | Personas are selectable teaching roles, not authentication. These journeys do not establish network security or every module's entity isolation. |
| Retry, rollback, and persisted results | `DistributionIT.inventoryReservationRetriesAndReleaseRollbackPersistAcrossRestart`; `DistributionIT.accountingBatchSourceKeysReplayExactlyAndRollbackAcrossRestart` | These are bounded Inventory and Accounting flows, not proof of atomic cross-module Workflow posting. |
| Demo seed permissions, failure recovery, and retry | `DemoDataServiceTest.seedRollbackRecoveryConcurrentRetryAndRealPages` | This is an `erp-demo-data` module test, not a packaged `DistributionIT` case. Standard and Large profile tests are also module-level; they do not complete spec 26. |

The named-module suite is a set of independently useful journeys, not a claim
that all ten end-to-end scenarios are complete or currently passing. Do not
infer an authorization guarantee beyond the tested local role checks.

Failsafe XML and diagnostic output are written under
`erp-acceptance-tests/target/failsafe-reports/`. Surefire unit-test reports
remain in each module's `target/surefire-reports/`. The acceptance module also
produces the Maven aggregate JaCoCo report during `verify`. Read
[`docs/acceptance-matrix.md`](../docs/acceptance-matrix.md) for scenario
traceability and known partial workflows; a passing test does not imply a
scenario is financially complete.