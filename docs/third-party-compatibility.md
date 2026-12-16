<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Exact-version third-party compatibility evidence

AI-generated educational example. Not production software.

**Evidence baseline:** `772bd1a4362bd20c0939d1e8b13c287d708f0564`.
This is a technical evidence assessment for the five priority compatibility
questions in [issue #307](https://github.com/kabutz/kitchensink/issues/307),
not legal advice or final distribution clearance. Exact runtime artifact
fingerprints are recorded in the [reactor notice inventory](third-party-runtime-notices.md).
The broader reactor dependency, test-only and Maven-plugin sets remain outside
this bounded assessment; their inventories are not compatibility findings.

## Application-boundary test references

Source inspection at the evidence baseline identified existing tests for
relevant local application boundaries:

- `localWorkflowPersistsAcrossRestart` and
  `platformEntityIsolationPersistsAcrossRetryAndRestart` in
  [`DistributionIT`](../erp-acceptance-tests/src/test/java/org/kitchensink/erp/acceptance/DistributionIT.java)
  cover local HTTP/CSRF and session-role behavior, entity/viewer isolation,
  and restart persistence.
- `inventoryReservationRetriesAndReleaseRollbackPersistAcrossRestart` in
  [`DistributionIT`](../erp-acceptance-tests/src/test/java/org/kitchensink/erp/acceptance/DistributionIT.java)
  covers reservation idempotency, release rollback and persistence across
  restart; `accountingBatchSourceKeysReplayExactlyAndRollbackAcrossRestart`
  covers source-key replay, conflict rejection, atomic rollback and restart.
- `seedRollbackRecoveryConcurrentRetryAndRealPages` in
  [`DemoDataServiceTest`](../erp-demo-data/src/test/java/org/kitchensink/erp/demodata/internal/DemoDataServiceTest.java)
  covers seed authorization, forced rollback, concurrent retry and operator
  routes; it is a module test, not a packaged `DistributionIT` case.

These are source-level coverage references, not execution results. No
application tests were run for this documentation audit.

## H2 database engine

**Artifact and use:** `com.h2database:h2:2.5.252` is a direct runtime
dependency in [`erp-app/pom.xml`](../erp-app/pom.xml), included as a separate
JAR in the flat distribution, and supplies the application's file-based H2
database. The resolved H2 POM has no license declaration or parent; its
manifest points to H2's license.

**Versioned evidence and terms:** H2's
[license](https://github.com/h2database/h2database/blob/version-2.5.252/h2/src/docsrc/html/license.html)
states **MPL-2.0 OR EPL-1.0**. The matching
[source tag](https://github.com/h2database/h2database/tree/version-2.5.252)
and [published source JAR](https://repo.maven.apache.org/maven2/com/h2database/h2/2.5.252/h2-2.5.252-sources.jar)
are available. The project preserves both license texts and does not modify
the H2 JAR. The included `org.h2.compress.CompressLZF` source has an additional
BSD-style notice, copied verbatim to
`../third-party/licenses/H2-2.5.252-CompressLZF-NOTICE.txt`.

**Assessment and open question:** MPL 2.0 sections 3.1–3.4 describe source,
notice and recipient-information duties for distributed covered software.
Mozilla's [MPL FAQ, question 14](https://www.mozilla.org/en-US/MPL/2.0/FAQ/#q14)
explains that section 3.3's GPL-family route requires a qualifying larger-work
combination and additional distribution under the secondary license; the
mere presence of an AGPL application does not establish those conditions.
Mozilla's [question 25](https://www.mozilla.org/en-US/MPL/2.0/FAQ/#q25)
discusses the effect of prior MPL 1.1 licensing. H2's published
2013 license described its former H2 License 1.0 as a modified MPL 1.1, and
the [2014 license-change commit](https://github.com/h2database/h2database/commit/08ec66d20a99)
records the move to MPL 2.0/EPL 1.0. The exact contributor-history effect on
secondary-license eligibility remains a **professional legal question**; the
available versioned evidence does not establish a confirmed incompatibility.
No exclusive license choice or legal conclusion is made here.

## Logback

**Artifacts and use:** `ch.qos.logback:logback-classic:1.6.6` and
`ch.qos.logback:logback-core:1.6.6` are separate runtime JARs supplied through
Spring Boot logging dependencies. The application distribution keeps the JARs
separate on its module path.

**Versioned evidence and terms:** the exact
[classic license](https://github.com/qos-ch/logback/blob/v_1.6.6/logback-classic/LICENSE.txt)
and [core license](https://github.com/qos-ch/logback/blob/v_1.6.6/logback-core/LICENSE.txt)
offer **EPL-2.0 OR LGPL-2.1-only**; the versioned source and published source
JARs are linked in the [notice](../THIRD-PARTY-NOTICES.md#logback). Both
alternatives and the LGPL text are retained. The
[upstream licensing guidance](https://logback.qos.ch/license.html) discusses
the LGPL option for GPL-bound distributors, and the
[FSF license list](https://www.gnu.org/licenses/license-list.en.html#LGPLv2.1)
describes LGPL 2.1's relationship to GPLv3.

**Assessment and open question:** these sources establish an available LGPL
licensing route, not compliance of this application's particular distribution.
LGPL 2.1 section 6 includes requirements concerning corresponding library
source and relinking or a suitable shared-library mechanism. The separate
module-path JARs are technical evidence that the files are not merged into the
application JAR; they do not prove that replacement works or that every
section 6 condition is met. Verify the actual downstream arrangement,
corresponding source and replacement path before making a compatibility claim.
That assessment remains **unperformed** and requires professional review.

## Jakarta Annotations

**Artifact and use:** `jakarta.annotation:jakarta.annotation-api:3.0.0` is
present in the reactor dependency inventory and the packaged runtime JAR set.
A repository source search found no direct first-party imports of
`jakarta.annotation`; its direct application use is therefore not established
by this audit. Its inclusion remains part of the actual distribution and must
not be omitted from the license review.

**Versioned evidence and terms:** the
[3.0.0 upstream notice](https://github.com/jakartaee/common-annotations-api/blob/3.0.0/NOTICE.md),
source headers and JAR notices state **EPL-2.0**, with the source also
potentially available under **GPL-2.0-only WITH Classpath-exception-2.0**
when the EPL 2.0 conditions for that secondary license are satisfied. The
matching source tag and source JAR are linked in the
[notice](../THIRD-PARTY-NOTICES.md#jakarta-annotations); the distribution
retains the EPL, GPL and exception texts and the artifact's original notices.

**Assessment and open question:** the secondary GPL/ClassPath option is
conditional, not an automatic relicensing of the API or a general exception
for the application. Whether the EPL conditions and the exception's
independent-module requirements apply to this exact packaged arrangement is
an **unresolved professional legal interpretation**. No confirmed
incompatibility is established by the available evidence.

## Tomcat embedded core

**Artifact and use:** `org.apache.tomcat.embed:tomcat-embed-core:11.0.27` is
a bundled runtime JAR used by the Spring Boot embedded web server. The JAR
contains XML schema and DTD resources in addition to Tomcat's Java code.

**Versioned evidence and terms:** the exact
[Tomcat 11.0.27 resource tree](https://github.com/apache/tomcat/tree/11.0.27/java/jakarta/servlet/resources),
[upstream LICENSE](https://github.com/apache/tomcat/blob/11.0.27/LICENSE),
and [upstream NOTICE](https://github.com/apache/tomcat/blob/11.0.27/NOTICE),
along with the JAR's `META-INF/LICENSE` and `META-INF/NOTICE`, identify
Apache-2.0 for the main component and separately licensed schema groups. The
copied versioned license in `../third-party/licenses/Tomcat-11.0.27-LICENSE.txt`
contains the Apache, CDDL-1.0 and EPL-2.0 texts; the matching notice is also
retained. A source-header scan of 57 `.xsd`/`.dtd` resources classified 16
with Apache headers, 20 with EPL-2.0 and conditional GPL/ClassPath terms, and
21 with CDDL/GPL/ClassPath-related notices. The corresponding GPL-2.0-only and
Classpath exception texts are included separately.

**Assessment and open question:** the reviewed schemas remain separate files
inside an otherwise unmodified third-party JAR; no Tomcat schema source is
vendored in the project source tree. Their presence and license families are
technical findings, not proof that the resources create an incompatible
combined work or that their alternatives are available in this distribution.
The legal effect of distributing these particular resources, and any
applicable source/notice duties, remains **unresolved**. The 57-file header
classification is not a full legal assessment.

## Bootstrap WebJar

**Artifact and use:** `org.webjars:bootstrap:5.3.8` is a direct compile
dependency of `erp-app` and is included in the runtime distribution for the
application's local styles and scripts.

**Versioned evidence and terms:** the
[WebJar 5.3.8 POM](https://repo.maven.apache.org/maven2/org/webjars/bootstrap/5.3.8/bootstrap-5.3.8.pom)
declares **Apache-2.0**, while Bootstrap's exact
[5.3.8 source license](https://github.com/twbs/bootstrap/blob/v5.3.8/LICENSE)
and included CSS/JavaScript identify **MIT**. The WebJar's contents and
source maps also include Popper **2.11.8**, matched against Bootstrap's
[versioned package lock](https://github.com/twbs/bootstrap/blob/v5.3.8/package-lock.json),
RFS **10.0.0** as identified by its
[Bootstrap update commit](https://github.com/twbs/bootstrap/commit/3ba7ca4f75c8),
and a manual Normalize.css fork in
[`scss/_reboot.scss`](https://github.com/twbs/bootstrap/blob/v5.3.8/scss/_reboot.scss).
The Popper, RFS,
Bootstrap and Normalize.css copyright/license notices are retained in the
distribution. The POM metadata is not treated as changing the payload's
upstream terms.

The [Bootstrap WebJar POM](https://repo.maven.apache.org/maven2/org/webjars/bootstrap/5.3.8/bootstrap-5.3.8.pom)
also lists `org.webjars:popper.js:2.9.3` as an optional dependency. That
coordinate is absent from the resolved reactor dependency inventory and the
packaged-runtime fingerprint inventory, so it is not inherited into this
application or shipped. The separate
[2.9.3 WebJar POM](https://repo.maven.apache.org/maven2/org/webjars/popper.js/2.9.3/popper.js-2.9.3.pom)
declares MIT, and the
[upstream v2.9.3 license](https://raw.githubusercontent.com/popperjs/popper-core/v2.9.3/LICENSE.md)
confirms MIT. This unused optional edge is distinct from the Popper 2.11.8
source embedded in Bootstrap 5.3.8; no compatibility conclusion about a
future distribution of the optional artifact is implied.

**Assessment and open question:** the reviewed MIT texts require retention
of copyright and permission notices, which are supplied. No incompatible
term has been identified in these reviewed notices; this is not a legal
conclusion about the complete distribution. The exact historical version and
provenance of Bootstrap's manual Normalize.css fork remain **unverified**,
and additional bundled/generated content beyond the inspected WebJar paths
has not been exhaustively audited.

## Disposition and remaining work

- **Confirmed incompatibility:** none established by this bounded assessment.
  This is not a statement that the complete binary distribution is compliant.
- **Professional legal interpretation still required:** H2's historical
  contributor licensing and any MPL secondary-license route; Logback's LGPL
  section 6 arrangement; Jakarta's conditional secondary license; the
  treatment of Tomcat's separately licensed resources in the combined
  distribution; and the WebJar POM's Apache-2.0 metadata in relation to its
  MIT-licensed payload.
- **Technical work not completed here:** verify the actual Logback replacement
  and complete-corresponding-source arrangement; establish the Normalize.css
  fork's provenance/version; review all other runtime dependencies, test-only
  artifacts and build-plugin dependencies; and verify the assembled
  distribution's final notices/source offer. These broader checks remain
  tracked by the
  [third-party follow-up issues](../THIRD-PARTY-NOTICES.md#license-texts-and-unresolved-release-blockers).
- **Publication status:** the unresolved items in
  [`THIRD-PARTY-NOTICES.md`](../THIRD-PARTY-NOTICES.md) continue to block
  publication of affected binary distributions pending owner/legal review.
  No source-publication determination is made here; corresponding-source and
  distribution source-offer requirements remain open. This report is not
  source or binary release clearance.