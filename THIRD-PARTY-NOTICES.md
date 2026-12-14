<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->

# Third-party notices

**Audit in progress:** this is not yet a complete inventory or a legal
compatibility assessment. Additional direct, transitive, test and build
dependencies and their distribution obligations must be reviewed before this
file can be treated as complete.

| Component | Version | License | Source | Use and distribution |
| --- | --- | --- | --- | --- |
| Apache Maven Wrapper scripts | 3.3.4 | Apache-2.0 | https://github.com/apache/maven-wrapper | Build tooling; `mvnw` and `mvnw.cmd` retain their upstream notices. |
| Bootstrap | 5.3.8 | MIT | https://getbootstrap.com/ | Bundled runtime webjar; copyright and license in [scripts/BOOTSTRAP-LICENSE.txt](scripts/BOOTSTRAP-LICENSE.txt). |

The original license notices and copyright statements remain applicable.
Compatibility of the full dependency set and the provenance and distribution
rights of the UI reference images have not yet been established. A component's
inclusion here does not constitute a conclusive legal opinion.

## Pending dependency investigation

A preliminary Maven dependency-tree inspection through `erp-app` found 97
distinct third-party artifacts across compile, runtime and test scopes. The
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
