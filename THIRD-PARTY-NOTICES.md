<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->

# Third-party notices

**Audit in progress:** this is not yet a complete inventory or a legal
compatibility assessment. Additional direct, transitive, test and build
dependencies and their distribution obligations must be reviewed before this
file can be treated as complete.

Preliminary evidence is available for [application dependencies](docs/third-party-inventory.md)
and [build-tool dependencies](docs/third-party-build-inventory.md). Neither
inventory is a completed compatibility or attribution review.

| Component | Version | License | Source | Use and distribution |
| --- | --- | --- | --- | --- |
| Apache Maven Wrapper scripts | 3.3.4 | Apache-2.0 | https://github.com/apache/maven-wrapper | Build tooling; `mvnw` and `mvnw.cmd` retain their upstream notices. |
| Bootstrap | 5.3.8 | MIT | https://getbootstrap.com/ | Bundled runtime webjar; copyright and license in `scripts/BOOTSTRAP-LICENSE.txt`. The WebJar POM also declares Apache-2.0; its wrapper and included test assets need separate review. |
| HikariCP | 7.1.0 | Apache-2.0 | https://github.com/brettwooldridge/HikariCP/tree/HikariCP-7.1.0 | Runtime JAR; upstream POM identifies Copyright (C) 2013, 2014 Brett Wooldridge. |
| H2 database engine | 2.5.252 | MPL-2.0 OR EPL-1.0 | https://github.com/h2database/h2database/tree/version-2.5.252 | Runtime JAR; Copyright 2004–2026 H2 Group. Applicable distribution obligations remain under review. |
| Logback | 1.6.6 | EPL-2.0 OR LGPL-2.1-only | https://logback.qos.ch/license.html | Runtime JARs; Copyright 1999–2026 QOS.ch. Applicable distribution obligations remain under review. |
| SnakeYAML | 2.7 | Apache-2.0 | https://central.sonatype.com/artifact/org.yaml/snakeyaml/2.7 | Runtime JAR; upstream source headers state Copyright (c) 2008, SnakeYAML. |
| Thymeleaf | 3.1.7.RELEASE | Apache-2.0 | https://github.com/thymeleaf/thymeleaf/tree/thymeleaf-3.1.7.RELEASE | Runtime JAR; original [NOTICE](third-party/licenses/Thymeleaf-NOTICE.txt). |
| JSpecify | 1.0.1 | Apache-2.0 | https://github.com/jspecify/jspecify/tree/v1.0.1 | Runtime JAR; license in the versioned upstream repository. |

The original license notices and copyright statements remain applicable.
Compatibility of the full dependency set has not yet been established.
A component's inclusion here does not constitute a conclusive legal opinion.

## License texts and unresolved release blockers

The binary distribution copies `third-party/licenses/`, containing the
unmodified Apache-2.0, MPL-2.0 and LGPL-2.1 texts published by their
respective licensors, the EPL-1.0 and EPL-2.0 texts from SPDX license-list-data
v3.27.0, and the versioned Thymeleaf notice. Their SHA-256 hashes are checked
by the repository license checker. The packaged Jakarta Annotation API JAR
itself contains `META-INF/LICENSE.md` and `META-INF/NOTICE.md`; other JARs
may likewise contain their upstream notices and must remain unmodified.
Maven Wrapper and Bootstrap retain their own notices and license texts.

The following questions **block a merge or release claiming completed license
compliance**; the inventory does not substitute POM declarations for a full
review:

- The [FSF license list](https://www.gnu.org/licenses/license-list.en.html)
  identifies Apache-2.0 and LGPL-2.1 as compatible with GPLv3, and discusses
  MPL-2.0's secondary-license conditions. This is helpful evidence, not a
  determination of every dependency's compatibility with this application's
  AGPL distribution. In particular, verify the chosen H2 and Logback license
  alternatives and their source, notice and modification obligations.
- Jakarta Annotation API 3.0.0's bundled notice declares EPL-2.0 OR
  GPL-2.0-only WITH Classpath-exception-2.0 and describes conditions on
  secondary licensing. Determine the applicable choice and interaction with
  AGPL-3.0-or-later; do not assume the exception resolves it.
- The Bootstrap WebJar POM declares Apache-2.0, while the Bootstrap payload
  identifies itself as MIT. Its 24 `scss/tests` entries and other embedded
  assets need provenance, license and attribution review.
- Inspect all other bundled runtime JARs and their version-specific notices,
  including nested third-party content. Complete the license and compatibility
  review of the test-only artifacts and build tooling; 19 resolved plugin
  artifacts have no locally resolved POM declaration. Test-only/build-only
  artifacts are not assumed to be shipped in the runtime distribution.
- Confirm Corresponding Source and installation instructions for the actual
  downstream deployment, including any independently modified components and
  the availability of the matching configured source URL. The archive helper
  provides a project source snapshot, not an assurance for every deployment.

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
