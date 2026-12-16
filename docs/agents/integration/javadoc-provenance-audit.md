<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Javadoc and provenance audit evidence

AI-generated educational example. Not production software.

**Issue:** #245. **Evidence baseline:** `8532fe172531cb61cbc5079e4691a8e99114764e`.
This is Integration's bounded technical audit record, not a license opinion or
release-compatibility conclusion. No foreign module, runtime configuration,
third-party notice, or license text was changed.

## Aggregate Javadoc and doclint

Ran `./mvnw -B -pl erp-app -am javadoc:aggregate` from the repository root at
the evidence baseline. Maven exited 0 with `BUILD SUCCESS`; the aggregate site
was generated at `target/reports/apidocs/index.html` (including
`CrmAddress.html`). There were **zero Javadoc errors and 100 Javadoc warnings**.
Every source warning is a missing `@param` tag in an `erp-crm` API record:

| Source file (warnings) | Missing `@param` tags |
| --- | --- |
| `CrmAccount.java` (11) | `id`, `entityId`, `reference`, `name`, `type`, `parentAccountId`, `customerIdentifier`, `supplierIdentifier`, `creditStatus`, `marketingConsent`, `mergedIntoAccountId` |
| `CrmAccountPage.java` (2) | `entries`, `hasNext` |
| `CrmActivity.java` (13) | `id`, `entityId`, `accountId`, `leadId`, `opportunityId`, `type`, `subject`, `details`, `dueDate`, `followUpDate`, `status`, `createdBy`, `createdAt` |
| `CrmAddress.java` (11) | `id`, `entityId`, `accountId`, `type`, `line1`, `line2`, `city`, `region`, `postalCode`, `countryCode`, `revision` |
| `CrmAddressHistory.java` (2) | `addressId`, `revision` |
| `CrmCampaign.java` (8) | `id`, `entityId`, `reference`, `name`, `targetAccountType`, `status`, `memberCount`, `createdAt` |
| `CrmCampaignMember.java` (4) | `accountId`, `accountReference`, `accountName`, `addedAt` |
| `CrmContact.java` (8) | `id`, `entityId`, `accountId`, `name`, `title`, `email`, `phone`, `marketingConsent` |
| `CrmLead.java` (12) | `id`, `entityId`, `reference`, `name`, `organizationName`, `accountType`, `email`, `phone`, `source`, `status`, `convertedAccountId`, `createdAt` |
| `CrmNote.java` (6) | `id`, `entityId`, `accountId`, `authorId`, `text`, `createdAt` |
| `CrmOpportunity.java` (10) | `id`, `entityId`, `accountId`, `reference`, `name`, `estimatedValue`, `currency`, `expectedCloseDate`, `stage`, `createdAt` |
| `CrmOpportunityRevision.java` (5) | `revision`, `estimatedValue`, `expectedCloseDate`, `changedBy`, `changedAt` |
| `CrmPage.java` (3) | `<T>`, `entries`, `hasNext` |
| `CrmTerritory.java` (5) | `id`, `entityId`, `reference`, `name`, `active` |
| **Total: 14 files** | **100 warnings** |

The earlier malformed `{@Percent}` tag is absent from
`erp-risk/src/main/java`; the aggregate run produced no Risk Javadoc warning.
These CRM records are outside Integration's ownership. No Javadoc suppression
or foreign-source edit was made; Planning should route this list to a bounded
CRM-owned documentation issue.

The wrapper also printed a nonfatal Jansi native-library warning because the
library could not be mapped from `/tmp`, and Guice printed a Java deprecation
warning for `sun.misc.Unsafe`. Neither contributed to the 100 Javadoc warnings
or failed the aggregate goal.

## Third-party provenance boundaries

- The [reactor dependency inventory](../../third-party-inventory.md) describes
  100 resolved artifacts across compile, runtime and test scopes; it explicitly
  remains preliminary. The [build-tool inventory](../../third-party-build-inventory.md)
  describes 534 local JARs as candidate plugin dependencies: 302 had a matching
  standard license/notice filename and 232 did not. These are filename/cache
  observations, not proof of actual loading, license terms or compatibility.
- [`THIRD-PARTY-NOTICES.md`](../../../THIRD-PARTY-NOTICES.md) still labels the
  audit incomplete and separates compatibility, attribution and source-
  availability follow-ups. The exact-version compatibility report covers five
  priority runtime questions only; it is not full-set clearance. This issue
  makes no licensing decision and does not complete issues #307–#309.
- Core-owned `erp-app/pom.xml` copies four third-party inventory documents into
  the distribution, but not `docs/third-party-compatibility.md`, despite
  relative links to that report in the copied root notices and reactor
  inventory. This would leave those links unresolved in the packaged docs.
  The packaging fix belongs to Core and was not made under this issue.
- The build inventory's 19 locally unresolved POM declarations and the root
  notice's remaining bundled-runtime, test-only and build-tool review items
  remain follow-ups. No conclusion is made about source sufficiency, license
  compatibility, or binary distribution compliance.

## Existing behavior-test source evidence

At this baseline, source inspection found:

- `DemoDataServiceTest#seedRollbackRecoveryConcurrentRetryAndRealPages` for
  seed authorization, forced rollback, concurrency, retry and operator routes;
- `DistributionIT#platformEntityIsolationPersistsAcrossRetryAndRestart` for
  entity/access boundaries and persistence;
- `DistributionIT#inventoryReservationRetriesAndReleaseRollbackPersistAcrossRestart`
  for Inventory retry/rollback persistence; and
- `DistributionIT#accountingBatchSourceKeysReplayExactlyAndRollbackAcrossRestart`
  for Accounting idempotency and atomic rollback.

These are source-level coverage references, not pass results for this audit.
No application tests were run for issue #245. The required
`./scripts/check-licenses.sh` completed with **1,504 files inspected and zero
errors**.

## Owner-scoped follow-ups

- Planning: route the 100 missing-`@param` warnings to the CRM module owner.
- Core: refresh the stale aggregate-Javadoc status in `docs/developer-guide.md`
  and resolve the packaged compatibility-report link gap described above.
- Integration's third-party follow-ups #307–#309 remain separate; no legal or
  source-availability conclusions are added by this report.