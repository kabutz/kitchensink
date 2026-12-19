<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->

# Third-party notices

**Audit in progress:** this is not yet a complete inventory or a legal
compatibility assessment. Additional direct, transitive, test and build
dependencies and their distribution obligations must be reviewed before this
file can be treated as complete.

Preliminary evidence is available for [application dependencies](docs/third-party-inventory.md)
and [build-tool dependencies](docs/third-party-build-inventory.md), with
fingerprinted artifact and notice filename inventories for
[reactor](docs/third-party-runtime-notices.md) and
[build artifacts](docs/third-party-build-notices.md). None is a completed
compatibility or attribution review. A bounded, exact-version assessment of
the five priority runtime questions is in the
[compatibility evidence report](docs/third-party-compatibility.md); it does
not establish final binary-distribution clearance.

| Component | Version | License | Source | Use and distribution |
| --- | --- | --- | --- | --- |
| Apache Maven Wrapper scripts | 3.3.4 | Apache-2.0 | https://github.com/apache/maven-wrapper | Build tooling; `mvnw` and `mvnw.cmd` retain their upstream notices. |
| Bootstrap WebJar | 5.3.8 | POM metadata: Apache-2.0; Bootstrap payload: MIT | [WebJar POM](https://repo.maven.apache.org/maven2/org/webjars/bootstrap/5.3.8/bootstrap-5.3.8.pom) / [Bootstrap source](https://github.com/twbs/bootstrap/tree/v5.3.8) | Bundled runtime WebJar; copyright and payload license in `scripts/BOOTSTRAP-LICENSE.txt`. See embedded assets below. |
| Popper | 2.11.8 | MIT | https://github.com/popperjs/popper-core/tree/v2.11.8 | Included in Bootstrap's JavaScript bundles and source maps; [copyright and license](third-party/licenses/Popper-2.11.8-MIT.txt). |
| RFS | 10.0.0 | MIT | https://github.com/twbs/rfs/tree/v10.0.0 | Vendored in Bootstrap SCSS; [copyright and license](third-party/licenses/RFS-10.0.0-MIT.txt). |
| Normalize.css | Version of original fork not identified | MIT | https://github.com/necolas/normalize.css | Bootstrap's `_reboot.scss` identifies its manual fork; [copyright and license](third-party/licenses/Normalize-css-MIT.txt). |
| Inter typeface | 4.1 | OFL-1.1 | https://github.com/rsms/inter/releases/tag/v4.1 | Embedded UI font: `InterVariable.woff2` from the official 4.1 release, subset to the Latin and Latin Extended ranges (`erp-platform/src/main/resources/static/kitchensink/fonts/`), served locally; [copyright and license](third-party/licenses/Inter-4.1-OFL-1.1.txt). The unmodified font name "Inter" is the Reserved Font Name; no Reserved Font Name is declared by the Inter Project, and the subset is distributed under the same OFL-1.1. |
| HikariCP | 7.1.0 | Apache-2.0 | https://github.com/brettwooldridge/HikariCP/tree/HikariCP-7.1.0 | Runtime JAR; upstream POM identifies Copyright (C) 2013, 2014 Brett Wooldridge. |
| Flyway Core | 12.11.0 | Apache-2.0 | https://github.com/flyway/flyway/tree/flyway-12.11.0 | Runtime JAR; embedded notice identifies Copyright (C) 2010–2026 Red Gate Software Ltd. |
| H2 database engine | 2.5.252 | MPL-2.0 OR EPL-1.0 | https://github.com/h2database/h2database/tree/version-2.5.252 | Runtime JAR; Copyright 2004–2026 H2 Group. Applicable distribution obligations remain under review. |
| Logback | 1.6.6 | EPL-2.0 OR LGPL-2.1-only | https://logback.qos.ch/license.html | Runtime JARs; Copyright 1999–2026 QOS.ch. Applicable distribution obligations remain under review. |
| SnakeYAML | 2.7 | Apache-2.0 | https://codeberg.org/snakeyaml/snakeyaml/src/tag/snakeyaml-2.7 | Runtime JAR; upstream source headers state Copyright (c) 2008, SnakeYAML. |
| Thymeleaf | 3.1.7.RELEASE | Apache-2.0 | https://github.com/thymeleaf/thymeleaf/tree/thymeleaf-3.1.7.RELEASE | Runtime JAR; original [NOTICE](third-party/licenses/Thymeleaf-NOTICE.txt). |
| JSpecify | 1.0.1 | Apache-2.0 | https://github.com/jspecify/jspecify/tree/v1.0.1 | Runtime JAR; source headers identify Copyright 2018–2020 The JSpecify Authors. |

The original license notices and copyright statements remain applicable.
Compatibility of the full dependency set has not yet been established.
A component's inclusion here does not constitute a conclusive legal opinion.

## Assessed priority components

The following describes the existing unmodified binaries, not a license change
to their code. Their notices and licenses remain in effect. Downstream
distributors must check that any modified version and distribution method
actually meets the applicable terms.

### H2 database engine

`com.h2database:h2:2.5.252` is distributed as a separate JAR; its manifest
points to the license, but it contains no standard-named embedded license
file. The [versioned H2 notice and license](https://github.com/h2database/h2database/blob/version-2.5.252/h2/src/docsrc/html/license.html)
states **MPL-2.0 OR EPL-1.0**. Both upstream alternatives are preserved; the
assessment below examines the MPL route without making an exclusive license
choice. Under MPL 2.0 sections 3.1–3.4, distributors must make the
covered source, including covered modifications, available under MPL terms
and inform recipients how to obtain it; preserve notices. The
[versioned H2 sources](https://github.com/h2database/h2database/tree/version-2.5.252)
and [published source JAR](https://repo.maven.apache.org/maven2/com/h2database/h2/2.5.252/h2-2.5.252-sources.jar)
are upstream sources for this version; a distributor must ensure those links
remain available or provide an equivalent copy. The unmodified binary and
the MPL and EPL texts are supplied. The exact versioned H2 license page is
also copied unchanged to `third-party/licenses/H2-2.5.252-LICENSE.html`. H2 is
provided **AS IS**, without warranty or liability as stated in the applicable
license.

The shipped JAR also contains `org.h2.compress.CompressLZF`. The header in
the corresponding 2.5.252 source file credits Marc Alexander Lehmann and
Oren J. Maurice and reproduces a BSD-style copyright, conditions and
disclaimer. That complete original header is supplied verbatim as
`third-party/licenses/H2-2.5.252-CompressLZF-NOTICE.txt`.

MPL 2.0 sections 1.12 and 3.3 expressly identify AGPLv3 as a secondary
license for a qualifying larger work if the covered software is not
incompatible with secondary licenses. The H2 2.5.252 source JAR was searched
for an Exhibit B incompatibility notice; none was found. This is evidence,
not proof that all contributors' historical licensing is compatible. It does
not convert the H2 JAR to AGPL or remove MPL obligations. See
[Mozilla's FAQ questions 7–10, 14 and 25](https://www.mozilla.org/en-US/MPL/2.0/FAQ/).
The [2013 upstream license document](https://github.com/h2database/h2database/blob/047d137e511282d8aa3fed2218a1e68bf2fc9fda/h2/src/docsrc/html/license.html)
described the former H2 License 1.0 as a modified MPL 1.1, offered with
EPL 1.0. Upstream's [2014 license-change commit](https://github.com/h2database/h2database/commit/08ec66d20a99)
records a change to MPL 2.0/EPL 1.0. Mozilla's FAQ explains that software
previously distributed under MPL 1.1 without a secondary license can be
incompatible with secondary licenses. Whether the old modified H2 license
and contributor history invoke that condition for the current artifact is
an unresolved legal question; the historical evidence does not establish a
confirmed incompatibility.

### Logback

`ch.qos.logback:logback-classic:1.6.6` and
`ch.qos.logback:logback-core:1.6.6` are separate unmodified JARs. Their
manifests name the EPL-2.0 and LGPL-2.1 licenses; the
[tagged upstream license](https://github.com/qos-ch/logback/blob/v_1.6.6/logback-classic/LICENSE.txt)
expressly offers either. We identify the LGPL-2.1 option and supply its full
text, preserving the alternative. The exact v_1.6.6 `LICENSE.txt` files for
classic and core are identical and copied unchanged to
`third-party/licenses/Logback-1.6.6-LICENSE.txt`. The
[FSF license list](https://www.gnu.org/licenses/license-list.en.html#LGPLv2.1)
describes LGPL 2.1 as GPLv3-compatible; Logback's
[licensing guidance](https://logback.qos.ch/license.html) expressly offers
LGPL for GPL-bound distributors. This establishes an upstream-identified
licensing option and relevant compatibility evidence, not a conclusion that
this application's binary distribution satisfies the LGPL conditions or is
legally compatible with AGPL. No blanket linking exception is asserted.

The [tagged source and build files](https://github.com/qos-ch/logback/tree/v_1.6.6)
and published source JARs for
[classic](https://repo.maven.apache.org/maven2/ch/qos/logback/logback-classic/1.6.6/logback-classic-1.6.6-sources.jar)
and [core](https://repo.maven.apache.org/maven2/ch/qos/logback/logback-core/1.6.6/logback-core-1.6.6-sources.jar)
are available upstream; distributors must provide the relevant complete
corresponding library source and notices in a manner permitted by LGPL
sections 1–2 and 6. Section 6 also addresses permission to modify the work
for the customer's own use and reverse engineer for debugging those changes,
and options for relinking or a suitable shared-library mechanism. The flat
distribution keeps separate module-path JARs and does not deliberately
prevent replacement; that fact alone is not proof every replacement works
or that all section 6 conditions are met. Preserve rights and test the actual
deployment arrangement.
The exact source JARs contain their module POMs and `module-info.java`;
the [versioned parent POM](https://github.com/qos-ch/logback/blob/v_1.6.6/pom.xml)
is in the upstream tagged repository. These observations are not a verified
complete, reproducible library build or a substitute for assessing LGPL
source and relinking obligations.

### Jakarta Annotations

`jakarta.annotation:jakarta.annotation-api:3.0.0` has `META-INF/LICENSE.md`
and `META-INF/NOTICE.md` in the shipped JAR and source JAR.
The [versioned notice](https://github.com/jakartaee/common-annotations-api/blob/3.0.0/NOTICE.md)
declares EPL-2.0 OR GPL-2.0-only WITH Classpath-exception-2.0, but its text
conditions secondary-license availability on EPL 2.0. The source headers
repeat that condition. The [Classpath exception](https://www.gnu.org/software/classpath/license.html)
permits linking independent modules under their own terms if the conditions
are met; it is not permission to relicense Jakarta code or a general exception
for KitchenSink. We supply the EPL-2.0, GPLv2 and exception texts and preserve
the original notices. The [versioned sources](https://github.com/jakartaee/common-annotations-api/tree/3.0.0)
and [source JAR](https://repo.maven.apache.org/maven2/jakarta/annotation/jakarta.annotation-api/3.0.0/jakarta.annotation-api-3.0.0-sources.jar)
are published upstream. Determine whether the secondary-license conditions
are satisfied for the exact artifact and whether its use qualifies as linking
independent modules; this is a legal interpretation requiring review, not a
confirmed incompatibility.

### Bootstrap WebJar

`org.webjars:bootstrap:5.3.8` contains 305 files: 32 CSS, 9 JavaScript,
99 SCSS, 22 source maps, 140 gzip copies and three Maven/manifest metadata
files; there are no standalone font, icon, image or SVG files. Its own POM
declares Apache-2.0 while the actual Bootstrap JavaScript and CSS state MIT.
Both notices are supplied, without assuming the wrapper declaration changes
the payload's terms. The WebJar contains no named license file.

The JavaScript bundle source map includes 55 `@popperjs/core` source files.
All 55 match the npm 2.11.8 package after verifying its SHA-512 against
Bootstrap's [v5.3.8 package lock](https://github.com/twbs/bootstrap/blob/v5.3.8/package-lock.json).
The separately included MIT notice credits Federico Zivolo. The source map
also embeds Bootstrap source. CSS maps embed Bootstrap SCSS, including RFS
and a manual Normalize.css fork. Bootstrap's
[RFS update commit](https://github.com/twbs/bootstrap/commit/3ba7ca4f75c8)
identifies v10.0.0; its MIT text and the Normalize.css MIT text are supplied.
The exact historical version of the Normalize fork is not established; the
supplied copyright and license are identical in upstream 4.2.0 and 8.0.1.
The 24 `scss/tests` entries include gzip copies of Bootstrap's own test files;
the three JavaScript helpers match the Bootstrap v5.3.8 tag and reference
`sass-true` and Jasmine without embedding those packages. The MIT texts require
retaining copyright and permission notices; the corresponding notices are
included in the distribution. The WebJar POM also lists optional
`org.webjars:popper.js:2.9.3`, which is not resolved or shipped; its MIT terms
and distinction from embedded Popper 2.11.8 are recorded in the
[compatibility evidence report](docs/third-party-compatibility.md). This
finding concerns the reviewed separate assets only and is not a legal
conclusion about the complete application distribution.

### Apache-licensed runtime components without complete embedded texts

The exact HikariCP 7.1.0, SnakeYAML 2.7 and JSpecify 1.0.1 runtime JARs
contain no standard-named standalone license or notice file. Their published
source JARs contain Apache-2.0 headers, including the copyrights above; the
respective versioned upstream license texts are
[HikariCP](https://github.com/brettwooldridge/HikariCP/blob/HikariCP-7.1.0/LICENSE),
[SnakeYAML](https://codeberg.org/snakeyaml/snakeyaml/src/tag/snakeyaml-2.7/LICENSE.txt)
and [JSpecify](https://github.com/jspecify/jspecify/blob/v1.0.1/LICENSE).
Flyway Core 12.11.0's JAR contains its copyright and Apache-2.0 notice, but
not the complete license text; the
[tagged upstream text](https://github.com/flyway/flyway/blob/flyway-12.11.0/LICENSE.txt)
matches that notice. The distribution supplies the full Apache-2.0 license
in `third-party/licenses/Apache-2.0.txt`. These upstream components remain
under their own terms.

Apache-2.0 requires providing the license, retaining applicable notices and
marking modifications; its terms are compatible with GPLv3-family licensing
according to the [FSF license list](https://www.gnu.org/licenses/license-list.en.html#apache2).
The observations above do not establish that every source file or embedded
component has been checked or that downstream modifications satisfy these
conditions.

SnakeYAML's source JAR also includes Google-origin escaper classes whose
headers state Copyright (c) 2008 Google Inc. and Apache-2.0; the corresponding
classes are present in the shipped JAR. Jackson Databind 3.1.8 includes
`LinkedDeque` and `PrivateMaxEntriesMap`, whose source headers credit Google
Inc. in 2011 and 2010 respectively and state Apache-2.0. The distributed
Jackson JAR retains its upstream notice and license. These observations do
not exhaust the copyright or provenance review of either artifact.

### Micrometer and Jackson nested notices

The `io.micrometer:micrometer-commons:1.18.0` runtime JAR contains classes
derived from Netty's internal logging code. Its shipped `META-INF/NOTICE`
identifies Netty, while the exact source JAR's `InternalLogger.java` header
also includes a QOS.ch copyright and MIT permission notice. A verbatim copy
of that header is supplied as
`third-party/licenses/Micrometer-1.18.0-InternalLogger-NOTICE.txt`.
The original [versioned source](https://github.com/micrometer-metrics/micrometer/blob/v1.18.0/micrometer-commons/src/main/java/io/micrometer/common/util/internal/logging/InternalLogger.java)
retains all three copyright and license statements.

The `tools.jackson.core:jackson-core:3.1.8` JAR ships a shaded
FastDoubleParser and Schubfach implementation. Its `META-INF/NOTICE`
references the separately embedded `FastDoubleParser-LICENSE`,
`FastDoubleParser-ThirdParty-LICENSE` and `Schubfach-LICENSE` files.
Those include MIT, Boost-1.0 and BSD-2-Clause notices and remain in the
unmodified JAR. The earlier filename-only scan missed these prefixed license
filenames; the reactor artifact inventory now includes them. These permissive
licenses have notice conditions; their presence does not establish that all
other bundled content has been reviewed.

### Spring Framework and Tomcat embedded components

The shipped `org.springframework:spring-core:7.1.0` includes relocated
ASM, CGLIB, JavaPoet and Objenesis classes under `org.springframework`.
Its embedded license identifies ASM 9.9.1 as BSD-3-Clause and the other
three as Apache-2.0. The complete upstream license, including ASM's
copyright, conditions and disclaimer and the Objenesis notice, and the
upstream notice have been copied unchanged from the exact JAR into
`third-party/licenses/Spring-Framework-7.1.0-LICENSE.txt` and
`third-party/licenses/Spring-Framework-7.1.0-NOTICE.txt`. Their presence in
the upstream notice does not establish that all other Spring JARs contain
each subcomponent.
The [source header for cglib's `LocalVariablesSorter`](https://github.com/spring-projects/spring-framework/blob/v7.1.0/spring-core/src/main/java/org/springframework/cglib/core/LocalVariablesSorter.java)
identifies an additional ASM copyright from 2000–2005 and the BSD-3-Clause
conditions; its exact header is supplied as
`third-party/licenses/Spring-Framework-7.1.0-Cglib-ASM-NOTICE.txt`.

The shipped `org.springframework.security:spring-security-crypto:7.2.0`
contains `BCrypt.class`. Its
[versioned source header](https://github.com/spring-projects/spring-security/blob/7.2.0/crypto/src/main/java/org/springframework/security/crypto/bcrypt/BCrypt.java)
credits Damien Miller and contains an ISC-style permission notice requiring
the copyright and permission notice in copies. The exact header is supplied
as `third-party/licenses/Spring-Security-7.2.0-BCrypt-NOTICE.txt`; it does not
relicense the surrounding Spring Security code.

The shipped `org.apache.tomcat.embed:tomcat-embed-core:11.0.27` contains
Java EE and Jakarta EE XML schemas. Its embedded `META-INF/LICENSE`
identifies respectively CDDL-1.0 and EPL-2.0 for the listed schemas, and
its `META-INF/NOTICE` identifies their provenance. Both original files
are copied unchanged to `third-party/licenses/Tomcat-11.0.27-*`. The
schemas remain separate third-party files in the Tomcat JAR; no claim is
made that the project's AGPL election relicenses them. The `javaee_8.xsd`
and `web-app_4_0.xsd` headers identify CDDL OR GPLv2 with Classpath
exception; `jakartaee_11.xsd` and `web-app_6_1.xsd` state EPL-2.0 with
conditional GPLv2/Classpath secondary licensing. The original source
and headers are available at the [Tomcat 11.0.27 tag](https://github.com/apache/tomcat/tree/11.0.27/java/jakarta/servlet/resources)
and inside the unmodified distributed JAR. Verify all listed schema headers,
the applicable source/notice obligations, and whether distribution as
separate resources affects the compatibility analysis. This is not a
finding of a confirmed incompatibility.

An initial header scan of all 57 `.xsd` and `.dtd` files in
`jakarta/servlet/resources/` found 16 with Apache headers, 20 with EPL and
conditional GPL/ClassPath notices, and 21 with CDDL/GPL/ClassPath notices.
This is a header classification, not a complete legal assessment.
The [FSF describes CDDL-1.0 and EPL-2.0 without a qualifying secondary
license as GPL-incompatible](https://www.gnu.org/licenses/license-list.en.html#CDDL).
That is a license-level assessment; it does not by itself determine whether
these separate schema resources create an incompatible combined work, or
whether their stated alternatives apply. Those are distinct questions.

## License texts and unresolved release blockers

The binary distribution copies `third-party/licenses/`, containing the
unmodified Apache-2.0, MPL-2.0, GPL-2.0, LGPL-2.1 and component MIT texts,
the EPL-1.0 and EPL-2.0 texts from SPDX license-list-data v3.27.0, the
Classpath exception, and versioned component notices. Tomcat's copied
versioned license also contains the CDDL-1.0 and EPL-2.0 terms. Their
SHA-256 hashes are checked by the repository license checker. The packaged
Jakarta Annotation API JAR itself contains `META-INF/LICENSE.md` and
`META-INF/NOTICE.md`; other JARs may likewise contain their upstream notices
and must remain unmodified. Maven Wrapper and Bootstrap retain their own
notices and license texts.

The following questions **block publication of affected binary distributions**
until resolved. They do not automatically block the project-owned source
licensing baseline. No specific source-repository publication incompatibility
has been established by this investigation; this is not a legal clearance.
Any issue affecting publication of vendored or combined source must be
identified and escalated separately. The inventory does not substitute POM
declarations for a full review:

- **Unresolved legal interpretation:** Jakarta's conditional secondary
  licensing and the exact linking arrangement require review as described
  above; no incompatibility has been established.
- **Unperformed work:** review whether H2's historical contributor licensing
  affects secondary-license eligibility and verify Logback section 6
  obligations for the actual deployment, including complete library source.
- Inspect all other bundled runtime JARs and their version-specific notices,
  including nested third-party content. Complete the license and compatibility
  review of the test-only artifacts and build tooling; 19 resolved plugin
  artifacts have no locally resolved POM declaration. Test-only/build-only
  artifacts are not assumed to be shipped in the runtime distribution.
- **Missing attribution/provenance investigation:** confirm the origin and
  version of the Normalize.css fork and inspect other embedded or generated
  content beyond the priority WebJar paths.
- **Unresolved application of separately licensed resources:** review the
  shipped Tomcat CDDL-1.0 and EPL-2.0 schemas and their respective
  redistribution and source obligations.
- Confirm Corresponding Source and installation instructions for the actual
  downstream deployment, including any independently modified components and
  the availability of the matching configured source URL. The archive helper
  provides a project source snapshot, not an assurance for every deployment.

Integration follow-ups cover [compatibility](https://github.com/kabutz/kitchensink/issues/307),
[license texts and attribution](https://github.com/kabutz/kitchensink/issues/308),
[third-party source availability](https://github.com/kabutz/kitchensink/issues/309),
[binary distribution compliance](https://github.com/kabutz/kitchensink/issues/310),
and [final release verification](https://github.com/kabutz/kitchensink/issues/311).
The project owner retains final publication authority.

## Pending dependency investigation

A preliminary Maven dependency-tree inspection through `erp-acceptance-tests`
found 100 distinct third-party artifacts across compile, runtime and test scopes; the
[preliminary inventory](docs/third-party-inventory.md) records the artifact,
observed scopes, POM licensing evidence and presence in the runtime JARs. The
following 15 artifact POMs did not directly declare a license; this does not
mean they are unlicensed, as declarations may be inherited or supplied
elsewhere. Their effective licensing, notices and compatibility require review:

| Coordinates | Scope reported |
| --- | --- |
| `ch.qos.logback:logback-classic:1.6.6` | compile, test |
| `ch.qos.logback:logback-core:1.6.6` | compile, test |
| `com.h2database:h2:2.5.252` | runtime |
| `commons-logging:commons-logging:1.4.0` | compile, test |
| `jakarta.xml.bind:jakarta.xml.bind-api:4.0.5` | test |
| `net.bytebuddy:byte-buddy:1.18.17` | test |
| `net.bytebuddy:byte-buddy-agent:1.18.17` | test |
| `org.awaitility:awaitility:4.3.0` | test |
| `org.flywaydb:flyway-core:12.11.0` | compile |
| `org.objenesis:objenesis:3.3` | test |
| `org.slf4j:jul-to-slf4j:2.0.20` | compile, test |
| `org.slf4j:slf4j-api:2.0.20` | compile, test |
| `org.thymeleaf:thymeleaf:3.1.7.RELEASE` | compile |
| `org.thymeleaf:thymeleaf-spring6:3.1.7.RELEASE` | compile |
| `org.xmlunit:xmlunit-core:2.14.0` | test |

This list excludes unresolved build-plugin dependencies and standalone modules
outside that reactor. Direct POM declarations are evidence to investigate,
not a completed review of the remaining components or their obligations.

Following locally available Maven parent POMs found declarations for 14 of
the 15 artifacts above. These are preliminary metadata observations, not
confirmation of the actual distribution terms or AGPL compatibility:

- `logback-parent:1.6.6`: EPL-2.0 and LGPL-2.1-only.
- `org.apache:apache:38`: Apache-2.0 (Commons Logging).
- `jakarta.xml.bind-api-parent:4.0.5`: Eclipse Distribution License 1.0.
- `byte-buddy-parent:1.18.17`, `awaitility-parent:4.3.0`,
  `flyway-parent:12.11.0`, `objenesis-parent:3.3`,
  `thymeleaf-parent:3.1.7.RELEASE` and `xmlunit-parent:2.14.0`:
  Apache License 2.0.
- `slf4j-bom:2.0.20`: MIT.

The local H2 POM had no license declaration or parent. Its JAR manifest points
to <https://h2database.com/html/license.html>, and the upstream `version-2.5.252`
license document identifies the dual license above. Distribution obligations
still need verification.

An inspection of the current runtime distribution found no file named
`LICENSE`, `LICENSE.txt`, `LICENSE.md`, `NOTICE`, `NOTICE.txt` or `NOTICE.md`
inside the following JARs: HikariCP 7.1.0, Bootstrap 5.3.8, H2 2.5.252,
JSpecify 1.0.1, Logback Classic and Core 1.6.6, SnakeYAML 2.7 and Thymeleaf
3.1.7.RELEASE. This filename check does not establish that the JARs have no
other notices, nor that redistribution requirements are met. Some license
texts and attributions are now supplied as described above; completeness of
the third-party texts, notices, attribution and obligations still requires
verification before release.
