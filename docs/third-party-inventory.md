<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->

# Preliminary Maven dependency inventory

AI-generated educational example. Not production software.

This is evidence for an **incomplete** license and distribution audit, not a
legal compatibility conclusion. It enumerates distinct third-party artifacts
in the resolved reactor dependency trees through `erp-acceptance-tests`, including test
dependencies. Scopes are as reported across those trees, not a declaration
that every artifact is distributed. The runtime column reflects filenames in
the actual `erp-app/target/distribution/lib` produced by the Java 25 build.
Declarations below are quoted from the artifact POM or a locally resolved
parent POM and may be inaccurate or incomplete. Upstream license files,
attributions, transitive notices and obligations require separate review.
Build plugins and standalone module resolution are not covered by this table.
The five priority shipped components assessed for exact-version evidence are
covered by the [compatibility report](third-party-compatibility.md); this does
not complete the review of the remaining artifacts.

| Artifact | Observed scopes | POM-declared license (source) | Runtime JAR |
| --- | --- | --- | --- |
| `ch.qos.logback:logback-classic:1.6.6` | compile,test | [EPL-2.0](https://www.eclipse.org/legal/epl-v20.html); [LGPL-2.1-only](https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html) (parent `ch.qos.logback:logback-parent:1.6.6`) | yes |
| `ch.qos.logback:logback-core:1.6.6` | compile,test | [EPL-2.0](https://www.eclipse.org/legal/epl-v20.html); [LGPL-2.1-only](https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html) (parent `ch.qos.logback:logback-parent:1.6.6`) | yes |
| `com.fasterxml.jackson.core:jackson-annotations:2.21` | compile | [The Apache Software License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) | yes |
| `com.h2database:h2:2.5.252` | runtime | No POM declaration; [upstream H2 2.5.252](https://github.com/h2database/h2database/blob/version-2.5.252/h2/src/docsrc/html/license.html) states MPL-2.0 OR EPL-1.0 | yes |
| `com.jayway.jsonpath:json-path:3.0.0` | test | [The Apache Software License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) | no |
| `com.vaadin.external.google:android-json:0.0.20131108.vaadin1` | test | [Apache License 2.0](http://www.apache.org/licenses/LICENSE-2.0) | no |
| `com.zaxxer:HikariCP:7.1.0` | compile | [The Apache Software License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) | yes |
| `commons-logging:commons-logging:1.4.0` | compile,test | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:38`) | yes |
| `io.micrometer:micrometer-commons:1.18.0` | compile,test | [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) | yes |
| `io.micrometer:micrometer-observation:1.18.0` | compile,test | [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) | yes |
| `jakarta.activation:jakarta.activation-api:2.1.4` | test | [EDL 1.0](http://www.eclipse.org/org/documents/edl-v10.php) | no |
| `jakarta.annotation:jakarta.annotation-api:3.0.0` | compile,test | [EPL 2.0](https://www.eclipse.org/legal/epl-2.0); [GPL2 w/ CPE](https://www.gnu.org/software/classpath/license.html) | yes |
| `jakarta.xml.bind:jakarta.xml.bind-api:4.0.5` | test | [Eclipse Distribution License - v 1.0](http://www.eclipse.org/org/documents/edl-v10.php) (parent `jakarta.xml.bind:jakarta.xml.bind-api-parent:4.0.5`) | no |
| `net.bytebuddy:byte-buddy:1.18.17` | test | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `net.bytebuddy:byte-buddy-parent:1.18.17`) | no |
| `net.bytebuddy:byte-buddy-agent:1.18.17` | test | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `net.bytebuddy:byte-buddy-parent:1.18.17`) | no |
| `net.minidev:accessors-smart:2.6.1` | test | [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) | no |
| `net.minidev:json-smart:2.6.1` | test | [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) | no |
| `org.apache.logging.log4j:log4j-api:2.26.1` | compile,test | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) | yes |
| `org.apache.logging.log4j:log4j-to-slf4j:2.26.1` | compile,test | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) | yes |
| `org.apache.tomcat.embed:tomcat-embed-core:11.0.27` | compile | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) | yes |
| `org.apache.tomcat.embed:tomcat-embed-el:11.0.27` | compile | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) | yes |
| `org.apache.tomcat.embed:tomcat-embed-websocket:11.0.27` | compile | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) | yes |
| `org.apiguardian:apiguardian-api:1.1.2` | test | [The Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) | no |
| `org.assertj:assertj-core:3.27.7` | test | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) | no |
| `org.attoparser:attoparser:2.0.10.RELEASE` | compile | [The Apache Software License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) | yes |
| `org.awaitility:awaitility:4.3.0` | test | [Apache 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.awaitility:awaitility-parent:4.3.0`) | no |
| `org.flywaydb:flyway-core:12.11.0` | compile | [Apache License, Version 2.0](https://github.com/flyway/flyway/blob/main/README.txt) (parent `org.flywaydb:flyway-parent:12.11.0`) | yes |
| `org.hamcrest:hamcrest:3.0` | test | [BSD-3-Clause](https://raw.githubusercontent.com/hamcrest/JavaHamcrest/master/LICENSE) | no |
| `org.jacoco:org.jacoco.core:0.8.16` | test | [EPL-2.0](https://www.eclipse.org/legal/epl-2.0/) (parent `org.jacoco:org.jacoco.build:0.8.16`) | no |
| `org.jspecify:jspecify:1.0.1` | compile,test | [The Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) | yes |
| `org.junit.jupiter:junit-jupiter:6.1.3` | test | [Eclipse Public License v2.0](https://www.eclipse.org/legal/epl-v20.html) | no |
| `org.junit.jupiter:junit-jupiter-api:6.1.3` | test | [Eclipse Public License v2.0](https://www.eclipse.org/legal/epl-v20.html) | no |
| `org.junit.jupiter:junit-jupiter-engine:6.1.3` | test | [Eclipse Public License v2.0](https://www.eclipse.org/legal/epl-v20.html) | no |
| `org.junit.jupiter:junit-jupiter-params:6.1.3` | test | [Eclipse Public License v2.0](https://www.eclipse.org/legal/epl-v20.html) | no |
| `org.junit.platform:junit-platform-commons:6.1.3` | test | [Eclipse Public License v2.0](https://www.eclipse.org/legal/epl-v20.html) | no |
| `org.junit.platform:junit-platform-engine:6.1.3` | test | [Eclipse Public License v2.0](https://www.eclipse.org/legal/epl-v20.html) | no |
| `org.mockito:mockito-core:5.24.0` | test | [MIT](https://opensource.org/licenses/MIT) | no |
| `org.mockito:mockito-junit-jupiter:5.24.0` | test | [MIT](https://opensource.org/licenses/MIT) | no |
| `org.objenesis:objenesis:3.3` | test | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.objenesis:objenesis-parent:3.3`) | no |
| `org.opentest4j:opentest4j:1.3.0` | test | [The Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) | no |
| `org.ow2.asm:asm-commons:9.11.1` | test | [BSD-3-Clause](https://asm.ow2.io/license.html) | no |
| `org.ow2.asm:asm-tree:9.11.1` | test | [BSD-3-Clause](https://asm.ow2.io/license.html) | no |
| `org.ow2.asm:asm:9.11.1` | test | [BSD-3-Clause](https://asm.ow2.io/license.html) | no |
| `org.skyscreamer:jsonassert:1.5.3` | test | [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) | no |
| `org.slf4j:jul-to-slf4j:2.0.20` | compile,test | [MIT](https://opensource.org/license/mit) (parent `org.slf4j:slf4j-bom:2.0.20`) | yes |
| `org.slf4j:slf4j-api:2.0.20` | compile,test | [MIT](https://opensource.org/license/mit) (parent `org.slf4j:slf4j-bom:2.0.20`) | yes |
| `org.springframework:spring-aop:7.1.0` | compile,test | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework:spring-beans:7.1.0` | compile,test | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework:spring-context:7.1.0` | compile,test | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework:spring-core:7.1.0` | compile,test | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework:spring-expression:7.1.0` | compile,test | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework:spring-jdbc:7.1.0` | compile | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework:spring-test:7.1.0` | test | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | no |
| `org.springframework:spring-tx:7.1.0` | compile | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework:spring-web:7.1.0` | compile | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework:spring-webmvc:7.1.0` | compile | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework.boot:spring-boot:4.2.0` | compile,test | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework.boot:spring-boot-autoconfigure:4.2.0` | compile,test | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework.boot:spring-boot-flyway:4.2.0` | compile | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework.boot:spring-boot-http-converter:4.2.0` | compile | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework.boot:spring-boot-jackson:4.2.0` | compile | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework.boot:spring-boot-jdbc:4.2.0` | compile | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework.boot:spring-boot-persistence:4.2.0` | compile | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework.boot:spring-boot-resttestclient:4.2.0` | test | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | no |
| `org.springframework.boot:spring-boot-security:4.2.0` | compile | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework.boot:spring-boot-servlet:4.2.0` | compile | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework.boot:spring-boot-sql:4.2.0` | compile | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework.boot:spring-boot-starter:4.2.0` | compile,test | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework.boot:spring-boot-starter-flyway:4.2.0` | compile | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework.boot:spring-boot-starter-jackson:4.2.0` | compile | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework.boot:spring-boot-starter-jackson-test:4.2.0` | test | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | no |
| `org.springframework.boot:spring-boot-starter-jdbc:4.2.0` | compile | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework.boot:spring-boot-starter-logging:4.2.0` | compile,test | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework.boot:spring-boot-starter-security:4.2.0` | compile | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework.boot:spring-boot-starter-test:4.2.0` | test | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | no |
| `org.springframework.boot:spring-boot-starter-thymeleaf:4.2.0` | compile | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework.boot:spring-boot-starter-tomcat:4.2.0` | compile | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework.boot:spring-boot-starter-tomcat-runtime:4.2.0` | compile | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework.boot:spring-boot-starter-webmvc:4.2.0` | compile | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework.boot:spring-boot-starter-webmvc-test:4.2.0` | test | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | no |
| `org.springframework.boot:spring-boot-test:4.2.0` | test | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | no |
| `org.springframework.boot:spring-boot-test-autoconfigure:4.2.0` | test | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | no |
| `org.springframework.boot:spring-boot-thymeleaf:4.2.0` | compile | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework.boot:spring-boot-tomcat:4.2.0` | compile | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework.boot:spring-boot-transaction:4.2.0` | compile | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework.boot:spring-boot-web-server:4.2.0` | compile | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework.boot:spring-boot-webmvc:4.2.0` | compile | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework.boot:spring-boot-webmvc-test:4.2.0` | test | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | no |
| `org.springframework.security:spring-security-config:7.2.0` | compile | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework.security:spring-security-core:7.2.0` | compile | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework.security:spring-security-crypto:7.2.0` | compile | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.springframework.security:spring-security-web:7.2.0` | compile | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) | yes |
| `org.thymeleaf:thymeleaf:3.1.7.RELEASE` | compile | [The Apache Software License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.thymeleaf:thymeleaf-parent:3.1.7.RELEASE`) | yes |
| `org.thymeleaf:thymeleaf-spring6:3.1.7.RELEASE` | compile | [The Apache Software License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.thymeleaf:thymeleaf-parent:3.1.7.RELEASE`) | yes |
| `org.unbescape:unbescape:1.1.8.RELEASE` | compile | [The Apache Software License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) | yes |
| `org.webjars:bootstrap:5.3.8` | compile | POM says Apache-2.0; bundled [Bootstrap](../scripts/BOOTSTRAP-LICENSE.txt) is MIT; wrapper metadata discrepancy needs review | yes |
| `org.xmlunit:xmlunit-core:2.14.0` | test | [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.xmlunit:xmlunit-parent:2.14.0`) | no |
| `org.yaml:snakeyaml:2.7` | compile,test | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) | yes |
| `tools.jackson.core:jackson-core:3.1.8` | compile | [The Apache Software License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) | yes |
| `tools.jackson.core:jackson-databind:3.1.8` | compile | [The Apache Software License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) | yes |

The `org.webjars:bootstrap` POM declares Apache-2.0 while the Bootstrap
payload and its upstream project are MIT-licensed. Treat wrapper and payload
as separate components and verify all bundled files before distribution.
