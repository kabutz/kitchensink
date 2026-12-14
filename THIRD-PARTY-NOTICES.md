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
| Bootstrap | 5.3.8 | MIT | https://getbootstrap.com/ | Bundled runtime webjar; copyright and license in [scripts/BOOTSTRAP-LICENSE.txt](scripts/BOOTSTRAP-LICENSE.txt). |
| H2 database engine | 2.5.252 | MPL-2.0 OR EPL-1.0 | https://github.com/h2database/h2database/tree/version-2.5.252 | Runtime JAR; Copyright 2004–2026 H2 Group. Applicable distribution obligations remain under review. |
| Logback | 1.6.6 | EPL-2.0 OR LGPL-2.1-only | https://logback.qos.ch/license.html | Runtime JARs; Copyright 1999–2026 QOS.ch. Applicable distribution obligations remain under review. |

The original license notices and copyright statements remain applicable.
Compatibility of the full dependency set has not yet been established.
A component's inclusion here does not constitute a conclusive legal opinion.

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
other notices, nor that redistribution requirements are met. Bootstrap's MIT
text is separately included in `scripts/BOOTSTRAP-LICENSE.txt`; the remaining
third-party license texts, notices, attribution and distribution obligations
must be verified and included as applicable before release.
