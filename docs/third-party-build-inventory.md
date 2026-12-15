<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->

# Preliminary build-tool dependency inventory

AI-generated educational example. Not production software.

This is an **unreviewed metadata inventory**, not a compatibility assessment.
`./mvnw -B -N dependency:resolve-plugins` resolved the root effective POM's
plugins, including managed plugins that are not necessarily executed. The
plugin and dependency rows below therefore do not establish actual usage or
distribution. Scope is build tooling; these are not application runtime JARs
unless independently listed in the [application inventory](third-party-inventory.md).
Licenses are copied from local artifact or parent POMs; choices, correctness,
attribution and obligations require upstream review. This does not inventory
every module-specific plugin, Maven itself or its wrapper dependencies.

For the 19 artifact POMs initially lacking declarations, an inspection of
their local JARs found Apache-2.0 license texts in Commons BeanUtils 1.7.0,
Commons Chain 1.1, Commons Digester 1.8 and cmdoption 0.2.0; Apache-1.1
texts in Commons Lang 1.0 and ORO 2.0.8; and a BSD-style license in JDOM
2.0.6.1. The Bouncy Castle provider JAR has an `org/bouncycastle/LICENSE.class`
containing license text, not a standalone text license file. The other
inspected JARs did not have standard-named standalone license files. These
are evidence from artifact contents, not completed upstream/version checks.
The Apache-1.1 entries are build-resolution artifacts, not bundled application
JARs; do not infer runtime incompatibility from their presence in this list.
The [build artifact notice inventory](third-party-build-notices.md) lists
SHA-256 fingerprints and matching notice filenames for all 534 local JARs:
302 contained a matching filename and 232 did not. Forty-eight matching
source JARs were cached. These are filename and cache checks only.

The successful Java 25 `clean verify` log shows executions of clean 3.5.0,
compiler 3.16.0, dependency 3.11.0, enforcer 3.5.0, failsafe 3.6.1, JaCoCo
0.8.16, jar 3.5.1, resources 3.5.0 and surefire 3.6.1. Their root-level
`dependency:resolve-plugins` sections contain 107 distinct artifact
coordinates. These are candidate dependencies for the executed plugins,
not proof that each is loaded in the build or that module-specific plugin
resolutions are identical. Of the 19 locally unresolved POM declarations
only `javax.inject:javax.inject:1` appears in these root sections; the
[published version-1 POM](https://repo.maven.apache.org/maven2/javax/inject/javax.inject/1/javax.inject-1.pom)
declares Apache-2.0. That metadata is additional evidence, not a complete
review of the executable plugin dependency graph.
All 107 candidate JARs were present locally; 69 contained standard-named
license/notice files and 38 did not. Seven corresponding source JARs were
present in the local Maven cache. These counts do not identify licenses or
prove that a JAR lacking a matching filename lacks notices elsewhere.

For the same 107 root-resolution candidates, matching standard source JARs
were retrieved from Maven Central or the local cache and scanned for
license-related filenames and selected license phrases in source headers.
Sixty-nine source JARs contained a matching filename, and 30 had files
matching the selected phrases. This is a targeted scan, not a complete
per-file audit, proof of actual loading, or verification that a standard
source JAR fully represents a separately classified binary.

Two version-specific findings illustrate why inherited POM metadata is not
sufficient:

- `com.github.javaparser:javaparser-core:3.28.2`, a candidate compiler-plugin
  dependency, offers LGPL-3.0-or-later or Apache terms in its source header.
  The [versioned upstream license](https://github.com/javaparser/javaparser/blob/javaparser-parent-3.28.2/LICENSE)
  confirms the choice. Its source and binary JARs had no filename matching
  the scan; this says nothing about other embedded notices. It is not in the
  application runtime distribution.
- `org.codehaus.plexus:plexus-compiler-api:2.17.0` inherits an Apache-2.0
  POM declaration, but the
  [versioned `Compiler.java` header](https://github.com/codehaus-plexus/plexus-compiler/blob/plexus-compiler-2.17.0/plexus-compiler-api/src/main/java/org/codehaus/plexus/compiler/Compiler.java)
  carries a Codehaus MIT copyright and permission notice. That file's
  terms must be preserved if redistributed. The source scan also found MIT
  headers in the corresponding compiler-manager and compiler-javac sources.
  These are build candidates, not shipped application runtime JARs.

## Resolved plugins

| Plugin artifact |
| --- |
| `io.github.ascopes:protobuf-maven-plugin:jar:5.1.12` |
| `io.github.git-commit-id:git-commit-id-maven-plugin:jar:9.2.0` |
| `org.apache.maven.plugins:maven-antrun-plugin:jar:3.2.0` |
| `org.apache.maven.plugins:maven-assembly-plugin:jar:3.8.0` |
| `org.apache.maven.plugins:maven-clean-plugin:jar:3.5.0` |
| `org.apache.maven.plugins:maven-compiler-plugin:jar:3.16.0` |
| `org.apache.maven.plugins:maven-dependency-plugin:jar:3.11.0` |
| `org.apache.maven.plugins:maven-deploy-plugin:jar:3.2.0` |
| `org.apache.maven.plugins:maven-enforcer-plugin:jar:3.5.0` |
| `org.apache.maven.plugins:maven-failsafe-plugin:jar:3.6.1` |
| `org.apache.maven.plugins:maven-help-plugin:jar:3.5.2` |
| `org.apache.maven.plugins:maven-install-plugin:jar:3.2.0` |
| `org.apache.maven.plugins:maven-invoker-plugin:jar:3.10.1` |
| `org.apache.maven.plugins:maven-jar-plugin:jar:3.5.1` |
| `org.apache.maven.plugins:maven-javadoc-plugin:jar:3.12.0` |
| `org.apache.maven.plugins:maven-release-plugin:jar:3.0.1` |
| `org.apache.maven.plugins:maven-resources-plugin:jar:3.5.0` |
| `org.apache.maven.plugins:maven-shade-plugin:jar:3.6.2` |
| `org.apache.maven.plugins:maven-site-plugin:jar:3.12.1` |
| `org.apache.maven.plugins:maven-source-plugin:jar:3.4.0` |
| `org.apache.maven.plugins:maven-surefire-plugin:jar:3.6.1` |
| `org.apache.maven.plugins:maven-war-plugin:jar:3.5.1` |
| `org.codehaus.mojo:build-helper-maven-plugin:jar:3.6.2` |
| `org.codehaus.mojo:versions-maven-plugin:jar:2.23.0` |
| `org.codehaus.mojo:xml-maven-plugin:jar:1.2.2` |
| `org.cyclonedx:cyclonedx-maven-plugin:jar:2.9.3` |
| `org.flywaydb:flyway-maven-plugin:jar:12.11.0` |
| `org.graalvm.buildtools:native-maven-plugin:jar:1.1.18` |
| `org.hibernate.orm:hibernate-maven-plugin:jar:7.4.15.Final` |
| `org.jacoco:jacoco-maven-plugin:jar:0.8.16` |
| `org.jetbrains.kotlin:kotlin-maven-plugin:jar:2.4.21` |
| `org.jooq:jooq-codegen-maven:jar:3.21.9` |
| `org.liquibase:liquibase-maven-plugin:jar:5.0.4` |
| `org.springframework.boot:spring-boot-maven-plugin:jar:4.2.0` |

## Resolved plugin artifacts

| Artifact | Local POM licensing evidence |
| --- | --- |
| `aopalliance:aopalliance:jar:1.0` | No resolved POM declaration; review required |
| `com.ethlo.time:itu:jar:1.10.2` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) |
| `com.fasterxml.jackson.core:jackson-annotations:jar:2.17.2` | [The Apache Software License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) |
| `com.fasterxml.jackson.core:jackson-annotations:jar:2.21` | [The Apache Software License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) |
| `com.fasterxml.jackson.core:jackson-core:jar:2.17.2` | [The Apache Software License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) |
| `com.fasterxml.jackson.core:jackson-databind:jar:2.17.2` | [The Apache Software License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) |
| `com.fasterxml.jackson.dataformat:jackson-dataformat-xml:jar:2.17.2` | [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `com.fasterxml.jackson:jackson-base:2.17.2`) |
| `com.fasterxml.jackson.dataformat:jackson-dataformat-yaml:jar:2.17.1` | [The Apache Software License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `com.fasterxml.jackson.dataformat:jackson-dataformats-text:2.17.1`) |
| `com.fasterxml.woodstox:woodstox-core:jar:6.7.0` | [The Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `com.fasterxml.woodstox:woodstox-core:jar:7.3.0` | [The Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `com.github.cliftonlabs:json-simple:jar:3.0.2` | [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `com.github.javaparser:javaparser-core:jar:3.28.2` | [GNU Lesser General Public License](http://www.gnu.org/licenses/lgpl-3.0.html); [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `com.github.luben:zstd-jni:jar:1.5.5-11` | [BSD 2-Clause License](https://opensource.org/licenses/BSD-2-Clause) |
| `com.github.luben:zstd-jni:jar:1.5.6-3` | [BSD 2-Clause License](https://opensource.org/licenses/BSD-2-Clause) |
| `com.github.luben:zstd-jni:jar:1.5.7-15` | [BSD 2-Clause License](https://opensource.org/licenses/BSD-2-Clause) |
| `com.github.luben:zstd-jni:jar:1.5.7-6` | [BSD 2-Clause License](https://opensource.org/licenses/BSD-2-Clause) |
| `com.github.luben:zstd-jni:jar:1.5.7-9` | [BSD 2-Clause License](https://opensource.org/licenses/BSD-2-Clause) |
| `com.github.openjson:openjson:jar:1.0.13` | [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `com.github.package-url:packageurl-java:jar:1.5.0` | [MIT](https://opensource.org/licenses/MIT) |
| `com.google.code.findbugs:jsr305:jar:2.0.0` | [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `com.google.code.findbugs:jsr305:jar:3.0.2` | [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `com.google.collections:google-collections:jar:1.0` | [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `com.google.errorprone:error_prone_annotations:jar:2.41.0` | [Apache 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `com.google.guava:failureaccess:jar:1.0.3` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `com.google.guava:guava-parent:33.4.0-android`) |
| `com.google.guava:guava:jar:16.0.1` | [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `com.google.guava:guava-parent:16.0.1`) |
| `com.google.guava:guava:jar:33.4.8-jre` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `com.google.guava:guava-parent:33.4.8-jre`) |
| `com.google.guava:guava:jar:33.5.0-jre` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `com.google.guava:guava-parent:33.5.0-jre`) |
| `com.google.guava:listenablefuture:jar:9999.0-empty-to-avoid-conflict-with-guava` | [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `com.google.guava:guava-parent:26.0-android`) |
| `com.google.inject:guice:jar:classes:5.1.0` | [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `com.google.inject:guice-parent:5.1.0`) |
| `com.google.j2objc:j2objc-annotations:jar:3.1` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `com.google.protobuf:protobuf-java:jar:4.36.2` | [BSD-3-Clause](https://opensource.org/licenses/BSD-3-Clause) (parent `com.google.protobuf:protobuf-parent:4.36.2`) |
| `com.googlecode.javaewah:JavaEWAH:jar:1.1.13` | [Apache 2](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `com.googlecode.javaewah:JavaEWAH:jar:1.2.3` | [Apache 2](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `com.networknt:json-schema-validator:jar:1.5.1` | [Apache License Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| `com.opencsv:opencsv:jar:5.12.0` | [Apache 2](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `com.sun.istack:istack-commons-runtime:jar:4.1.2` | [Eclipse Distribution License - v 1.0](http://www.eclipse.org/org/documents/edl-v10.php) (parent `com.sun.istack:istack-commons:4.1.2`) |
| `com.thoughtworks.qdox:qdox:jar:2.2.0` | [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `com.thoughtworks.xstream:xstream:jar:1.4.21` | [BSD-3-Clause](http://x-stream.github.io/license.html) (parent `com.thoughtworks.xstream:xstream-parent:1.4.21`) |
| `com.vladsch.flexmark:flexmark-all:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-ext-abbreviation:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-ext-admonition:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-ext-anchorlink:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-ext-aside:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-ext-attributes:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-ext-autolink:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-ext-definition:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-ext-emoji:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-ext-enumerated-reference:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-ext-escaped-character:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-ext-footnotes:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-ext-gfm-issues:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-ext-gfm-strikethrough:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-ext-gfm-tables:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-ext-gfm-tasklist:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-ext-gfm-users:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-ext-gitlab:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-ext-ins:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-ext-jekyll-front-matter:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-ext-jekyll-tag:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-ext-macros:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-ext-media-tags:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-ext-superscript:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-ext-tables:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-ext-toc:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-ext-typographic:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-ext-wikilink:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-ext-xwiki-macros:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-ext-yaml-front-matter:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-ext-youtube-embedded:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-formatter:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-html-parser:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-jira-converter:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-profile-pegdown:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-util:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark-youtrack-converter:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `com.vladsch.flexmark:flexmark:jar:0.42.14` | [BSD 2-Clause License](http://opensource.org/licenses/BSD-2-Clause) (parent `com.vladsch.flexmark:flexmark-java:0.42.14`) |
| `commons-beanutils:commons-beanutils:jar:1.11.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:34`) |
| `commons-beanutils:commons-beanutils:jar:1.7.0` | No resolved POM declaration; review required |
| `commons-beanutils:commons-beanutils:jar:1.9.4` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:19`) |
| `commons-chain:commons-chain:jar:1.1` | No resolved POM declaration; review required |
| `commons-codec:commons-codec:jar:1.11` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:18`) |
| `commons-codec:commons-codec:jar:1.17.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:31`) |
| `commons-codec:commons-codec:jar:1.17.1` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:32`) |
| `commons-codec:commons-codec:jar:1.19.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `commons-codec:commons-codec:jar:1.22.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:37`) |
| `commons-codec:commons-codec:jar:1.22.1` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:39`) |
| `commons-collections:commons-collections:jar:3.2.2` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:16`) |
| `commons-digester:commons-digester:jar:1.8` | No resolved POM declaration; review required |
| `commons-io:commons-io:jar:2.11.0` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:23`) |
| `commons-io:commons-io:jar:2.16.1` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:31`) |
| `commons-io:commons-io:jar:2.18.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:33`) |
| `commons-io:commons-io:jar:2.19.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:33`) |
| `commons-io:commons-io:jar:2.20.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `commons-io:commons-io:jar:2.21.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `commons-io:commons-io:jar:2.22.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:37`) |
| `commons-io:commons-io:jar:2.6` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:18`) |
| `commons-lang:commons-lang:jar:1.0` | No resolved POM declaration; review required |
| `commons-lang:commons-lang:jar:2.4` | [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:4`) |
| `commons-logging:commons-logging:jar:1.2` | [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:13`) |
| `commons-logging:commons-logging:jar:1.3.5` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:33`) |
| `de.tototec:de.tototec.cmdoption:jar:0.2.0` | No resolved POM declaration; review required |
| `dom4j:dom4j:jar:1.1` | No resolved POM declaration; review required |
| `eu.maveniverse.maven.domtrip:domtrip-core:jar:1.5.1` | [EPLv2](https://www.eclipse.org/legal/epl-v20.html) (parent `eu.maveniverse.maven.parent:parent:52`) |
| `eu.maveniverse.maven.domtrip:domtrip-maven:jar:1.5.1` | [EPLv2](https://www.eclipse.org/legal/epl-v20.html) (parent `eu.maveniverse.maven.parent:parent:52`) |
| `io.airlift:aircompressor:jar:0.27` | [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0.html) |
| `io.github.ascopes:protobuf-maven-plugin:jar:5.1.12` | [The Apache Software License, Version 2.0](https://raw.githubusercontent.com/ascopes/protobuf-maven-plugin/main/LICENSE.txt) (parent `io.github.ascopes:protobuf-maven-plugin-parent:5.1.12`) |
| `io.github.git-commit-id:git-commit-id-maven-plugin:jar:9.2.0` | [GNU Lesser General Public License 3.0](http://www.gnu.org/licenses/lgpl-3.0.txt) |
| `io.github.git-commit-id:git-commit-id-plugin-core:jar:6.2.0` | [GNU Lesser General Public License 3.0](http://www.gnu.org/licenses/lgpl-3.0.txt) |
| `io.github.x-stream:mxparser:jar:1.2.2` | [Indiana University Extreme! Lab Software License](https://raw.githubusercontent.com/x-stream/mxparser/master/LICENSE.txt) |
| `io.micrometer:micrometer-commons:jar:1.18.0` | [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `io.micrometer:micrometer-observation:jar:1.18.0` | [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `io.r2dbc:r2dbc-spi:jar:1.0.0.RELEASE` | [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) |
| `jakarta.activation:jakarta.activation-api:jar:2.1.3` | [EDL 1.0](http://www.eclipse.org/org/documents/edl-v10.php) |
| `jakarta.activation:jakarta.activation-api:jar:2.1.4` | [EDL 1.0](http://www.eclipse.org/org/documents/edl-v10.php) |
| `jakarta.inject:jakarta.inject-api:jar:2.0.1` | [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `jakarta.json:jakarta.json-api:jar:2.1.3` | [Eclipse Public License 2.0](https://projects.eclipse.org/license/epl-2.0); [GNU General Public License, version 2 with the GNU Classpath Exception](https://projects.eclipse.org/license/secondary-gpl-2.0-cp) |
| `jakarta.persistence:jakarta.persistence-api:jar:3.2.0` | [Eclipse Public License v. 2.0](http://www.eclipse.org/legal/epl-2.0); [Eclipse Distribution License v. 1.0](http://www.eclipse.org/org/documents/edl-v10.php) |
| `jakarta.transaction:jakarta.transaction-api:jar:2.0.1` | [EPL 2.0](http://www.eclipse.org/legal/epl-2.0); [GPL2 w/ CPE](https://www.gnu.org/software/classpath/license.html) |
| `jakarta.xml.bind:jakarta.xml.bind-api:jar:4.0.2` | [Eclipse Distribution License - v 1.0](http://www.eclipse.org/org/documents/edl-v10.php) (parent `jakarta.xml.bind:jakarta.xml.bind-api-parent:4.0.2`) |
| `jakarta.xml.bind:jakarta.xml.bind-api:jar:4.0.4` | [Eclipse Distribution License - v 1.0](http://www.eclipse.org/org/documents/edl-v10.php) (parent `jakarta.xml.bind:jakarta.xml.bind-api-parent:4.0.4`) |
| `javax.annotation:javax.annotation-api:jar:1.2` | [CDDL + GPLv2 with classpath exception](https://glassfish.dev.java.net/nonav/public/CDDL+GPL.html) |
| `javax.annotation:javax.annotation-api:jar:1.3.2` | [CDDL + GPLv2 with classpath exception](https://github.com/javaee/javax.annotation/blob/master/LICENSE) |
| `javax.enterprise:cdi-api:jar:1.2` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.html) |
| `javax.inject:javax.inject:jar:1` | No resolved POM declaration; review required |
| `javax.servlet:javax.servlet-api:jar:3.1.0` | [CDDL + GPLv2 with classpath exception](https://glassfish.dev.java.net/nonav/public/CDDL+GPL.html) |
| `javax.xml.bind:jaxb-api:jar:2.3.1` | [CDDL 1.1](https://oss.oracle.com/licenses/CDDL+GPL-1.1); [GPL2 w/ CPE](https://oss.oracle.com/licenses/CDDL+GPL-1.1) (parent `javax.xml.bind:jaxb-api-parent:2.3.1`) |
| `junit:junit:jar:4.13.2` | [Eclipse Public License 1.0](http://www.eclipse.org/legal/epl-v10.html) |
| `net.bytebuddy:byte-buddy:jar:1.18.14` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `net.bytebuddy:byte-buddy-parent:1.18.14`) |
| `net.i2p.crypto:eddsa:jar:0.3.0` | [CC0 1.0 Universal](https://creativecommons.org/publicdomain/zero/1.0/) |
| `net.java.dev.jna:jna-platform:jar:5.17.0` | [LGPL-2.1-or-later](https://www.gnu.org/licenses/old-licenses/lgpl-2.1); [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) |
| `net.java.dev.jna:jna:jar:5.17.0` | [LGPL-2.1-or-later](https://www.gnu.org/licenses/old-licenses/lgpl-2.1); [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) |
| `nu.studer:java-ordered-properties:jar:1.0.4` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.antlr:antlr4-runtime:jar:4.13.2` | [BSD-3-Clause](https://www.antlr.org/license.html) (parent `org.antlr:antlr4-master:4.13.2`) |
| `org.antlr:antlr4-runtime:jar:4.7.2` | [The BSD License](http://www.antlr.org/license.html) (parent `org.antlr:antlr4-master:4.7.2`) |
| `org.apache-extras.beanshell:bsh:jar:2.0b6` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.apache.ant:ant-launcher:jar:1.10.15` | [The Apache Software License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache.ant:ant-parent:1.10.15`) |
| `org.apache.ant:ant:jar:1.10.15` | [The Apache Software License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache.ant:ant-parent:1.10.15`) |
| `org.apache.commons:commons-collections4:jar:4.4` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:21`) |
| `org.apache.commons:commons-collections4:jar:4.5.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:33`) |
| `org.apache.commons:commons-collections4:jar:4.6.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:39`) |
| `org.apache.commons:commons-compress:jar:1.20` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:21`) |
| `org.apache.commons:commons-compress:jar:1.26.1` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:31`) |
| `org.apache.commons:commons-compress:jar:1.26.2` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:31`) |
| `org.apache.commons:commons-compress:jar:1.27.1` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:33`) |
| `org.apache.commons:commons-compress:jar:1.28.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `org.apache.commons:commons-digester3:jar:3.2` | [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:9`) |
| `org.apache.commons:commons-lang3:jar:3.12.0` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:23`) |
| `org.apache.commons:commons-lang3:jar:3.14.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:30`) |
| `org.apache.commons:commons-lang3:jar:3.16.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:33`) |
| `org.apache.commons:commons-lang3:jar:3.17.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:33`) |
| `org.apache.commons:commons-lang3:jar:3.18.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `org.apache.commons:commons-lang3:jar:3.19.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `org.apache.commons:commons-lang3:jar:3.20.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `org.apache.commons:commons-lang3:jar:3.21.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:39`) |
| `org.apache.commons:commons-lang3:jar:3.8.1` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:19`) |
| `org.apache.commons:commons-text:jar:1.10.0` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:27`) |
| `org.apache.commons:commons-text:jar:1.12.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:31`) |
| `org.apache.commons:commons-text:jar:1.14.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `org.apache.commons:commons-text:jar:1.15.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `org.apache.commons:commons-text:jar:1.3` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:19`) |
| `org.apache.groovy:groovy-json:jar:4.0.31` | [The Apache Software License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.apache.groovy:groovy-xml:jar:4.0.31` | [The Apache Software License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.apache.groovy:groovy:jar:4.0.31` | [The Apache Software License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.apache.httpcomponents.client5:httpclient5:jar:5.6.5` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:27`) |
| `org.apache.httpcomponents.core5:httpcore5-h2:jar:5.4.4` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:27`) |
| `org.apache.httpcomponents.core5:httpcore5:jar:5.4.4` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:27`) |
| `org.apache.httpcomponents:httpclient:jar:4.5.13` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache.httpcomponents:httpcomponents-client:4.5.13`) |
| `org.apache.httpcomponents:httpclient:jar:4.5.14` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache.httpcomponents:httpcomponents-client:4.5.14`) |
| `org.apache.httpcomponents:httpcore:jar:4.4.14` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache.httpcomponents:httpcomponents-core:4.4.14`) |
| `org.apache.httpcomponents:httpcore:jar:4.4.16` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache.httpcomponents:httpcomponents-core:4.4.16`) |
| `org.apache.maven.doxia:doxia-core:jar:1.11.1` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:23`) |
| `org.apache.maven.doxia:doxia-core:jar:2.0.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:33`) |
| `org.apache.maven.doxia:doxia-core:jar:2.1.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:37`) |
| `org.apache.maven.doxia:doxia-decoration-model:jar:1.11.1` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:23`) |
| `org.apache.maven.doxia:doxia-integration-tools:jar:1.11.1` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:23`) |
| `org.apache.maven.doxia:doxia-integration-tools:jar:2.0.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:33`) |
| `org.apache.maven.doxia:doxia-integration-tools:jar:2.1.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:37`) |
| `org.apache.maven.doxia:doxia-logging-api:jar:1.11.1` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:23`) |
| `org.apache.maven.doxia:doxia-module-apt:jar:1.11.1` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:23`) |
| `org.apache.maven.doxia:doxia-module-apt:jar:2.0.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:33`) |
| `org.apache.maven.doxia:doxia-module-confluence:jar:1.11.1` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:23`) |
| `org.apache.maven.doxia:doxia-module-docbook-simple:jar:1.11.1` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:23`) |
| `org.apache.maven.doxia:doxia-module-fml:jar:1.11.1` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:23`) |
| `org.apache.maven.doxia:doxia-module-markdown:jar:1.11.1` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:23`) |
| `org.apache.maven.doxia:doxia-module-twiki:jar:1.11.1` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:23`) |
| `org.apache.maven.doxia:doxia-module-xdoc:jar:1.11.1` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:23`) |
| `org.apache.maven.doxia:doxia-module-xdoc:jar:2.0.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:33`) |
| `org.apache.maven.doxia:doxia-module-xhtml5:jar:1.11.1` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:23`) |
| `org.apache.maven.doxia:doxia-module-xhtml5:jar:2.0.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:33`) |
| `org.apache.maven.doxia:doxia-module-xhtml:jar:1.11.1` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:23`) |
| `org.apache.maven.doxia:doxia-sink-api:jar:1.0` | [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:4`) |
| `org.apache.maven.doxia:doxia-sink-api:jar:1.11.1` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:23`) |
| `org.apache.maven.doxia:doxia-sink-api:jar:2.0.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:33`) |
| `org.apache.maven.doxia:doxia-sink-api:jar:2.1.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:37`) |
| `org.apache.maven.doxia:doxia-site-model:jar:2.0.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:33`) |
| `org.apache.maven.doxia:doxia-site-renderer:jar:1.11.1` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:23`) |
| `org.apache.maven.doxia:doxia-site-renderer:jar:2.0.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:33`) |
| `org.apache.maven.doxia:doxia-skin-model:jar:1.11.1` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:23`) |
| `org.apache.maven.doxia:doxia-skin-model:jar:2.0.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:33`) |
| `org.apache.maven.enforcer:enforcer-api:jar:3.5.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:32`) |
| `org.apache.maven.enforcer:enforcer-rules:jar:3.5.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:32`) |
| `org.apache.maven.plugin-tools:maven-plugin-annotations:jar:3.7.0` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:27`) |
| `org.apache.maven.plugin-tools:maven-plugin-tools-generators:jar:3.15.2` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `org.apache.maven.plugins:maven-antrun-plugin:jar:3.2.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `org.apache.maven.plugins:maven-assembly-plugin:jar:3.8.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `org.apache.maven.plugins:maven-clean-plugin:jar:3.5.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:34`) |
| `org.apache.maven.plugins:maven-compiler-plugin:jar:3.14.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:33`) |
| `org.apache.maven.plugins:maven-compiler-plugin:jar:3.16.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:39`) |
| `org.apache.maven.plugins:maven-dependency-plugin:jar:3.11.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:38`) |
| `org.apache.maven.plugins:maven-deploy-plugin:jar:3.2.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:39`) |
| `org.apache.maven.plugins:maven-enforcer-plugin:jar:3.5.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:32`) |
| `org.apache.maven.plugins:maven-failsafe-plugin:jar:3.6.1` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:40`) |
| `org.apache.maven.plugins:maven-help-plugin:jar:3.5.2` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:39`) |
| `org.apache.maven.plugins:maven-install-plugin:jar:3.2.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:39`) |
| `org.apache.maven.plugins:maven-invoker-plugin:jar:3.10.1` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:37`) |
| `org.apache.maven.plugins:maven-jar-plugin:jar:3.5.1` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:39`) |
| `org.apache.maven.plugins:maven-javadoc-plugin:jar:3.12.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `org.apache.maven.plugins:maven-release-plugin:jar:3.0.1` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:29`) |
| `org.apache.maven.plugins:maven-resources-plugin:jar:3.5.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:37`) |
| `org.apache.maven.plugins:maven-shade-plugin:jar:3.6.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:32`) |
| `org.apache.maven.plugins:maven-shade-plugin:jar:3.6.2` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:37`) |
| `org.apache.maven.plugins:maven-site-plugin:jar:3.12.1` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:26`) |
| `org.apache.maven.plugins:maven-source-plugin:jar:3.4.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `org.apache.maven.plugins:maven-surefire-plugin:jar:3.6.1` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:40`) |
| `org.apache.maven.plugins:maven-war-plugin:jar:3.5.1` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `org.apache.maven.release:maven-release-api:jar:3.0.1` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:29`) |
| `org.apache.maven.release:maven-release-manager:jar:3.0.1` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:29`) |
| `org.apache.maven.release:maven-release-oddeven-policy:jar:3.0.1` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:29`) |
| `org.apache.maven.release:maven-release-semver-policy:jar:3.0.1` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:29`) |
| `org.apache.maven.reporting:maven-reporting-api:jar:3.0` | [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:7`) |
| `org.apache.maven.reporting:maven-reporting-api:jar:3.1.1` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:23`) |
| `org.apache.maven.reporting:maven-reporting-api:jar:4.0.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:33`) |
| `org.apache.maven.reporting:maven-reporting-exec:jar:1.6.0` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:23`) |
| `org.apache.maven.reporting:maven-reporting-impl:jar:4.0.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:33`) |
| `org.apache.maven.resolver:maven-resolver-api:jar:1.4.1` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:21`) |
| `org.apache.maven.resolver:maven-resolver-api:jar:1.9.24` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `org.apache.maven.resolver:maven-resolver-api:jar:1.9.27` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:37`) |
| `org.apache.maven.resolver:maven-resolver-api:jar:2.0.24` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:40`) |
| `org.apache.maven.resolver:maven-resolver-impl:jar:1.9.24` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `org.apache.maven.resolver:maven-resolver-named-locks:jar:1.9.24` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `org.apache.maven.resolver:maven-resolver-spi:jar:1.9.24` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `org.apache.maven.resolver:maven-resolver-util:jar:1.4.1` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:21`) |
| `org.apache.maven.resolver:maven-resolver-util:jar:1.9.24` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `org.apache.maven.resolver:maven-resolver-util:jar:1.9.25` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `org.apache.maven.resolver:maven-resolver-util:jar:1.9.27` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:37`) |
| `org.apache.maven.resolver:maven-resolver-util:jar:2.0.24` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:40`) |
| `org.apache.maven.scm:maven-scm-api:jar:2.0.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:29`) |
| `org.apache.maven.scm:maven-scm-manager-plexus:jar:2.0.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:29`) |
| `org.apache.maven.scm:maven-scm-provider-git-commons:jar:2.0.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:29`) |
| `org.apache.maven.scm:maven-scm-provider-gitexe:jar:2.0.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:29`) |
| `org.apache.maven.scm:maven-scm-provider-hg:jar:2.0.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:29`) |
| `org.apache.maven.scm:maven-scm-provider-jgit:jar:2.0.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:29`) |
| `org.apache.maven.scm:maven-scm-provider-svn-commons:jar:2.0.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:29`) |
| `org.apache.maven.scm:maven-scm-provider-svnexe:jar:2.0.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:29`) |
| `org.apache.maven.shared:file-management:jar:3.2.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:34`) |
| `org.apache.maven.shared:maven-artifact-transfer:jar:0.13.1` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:23`) |
| `org.apache.maven.shared:maven-common-artifact-filters:jar:3.4.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:32`) |
| `org.apache.maven.shared:maven-dependency-analyzer:jar:1.14.1` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:32`) |
| `org.apache.maven.shared:maven-dependency-analyzer:jar:1.17.1` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:38`) |
| `org.apache.maven.shared:maven-dependency-tree:jar:3.3.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:32`) |
| `org.apache.maven.shared:maven-filtering:jar:3.4.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:33`) |
| `org.apache.maven.shared:maven-filtering:jar:3.5.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:37`) |
| `org.apache.maven.shared:maven-invoker:jar:3.2.0` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:25`) |
| `org.apache.maven.shared:maven-invoker:jar:3.3.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:32`) |
| `org.apache.maven.shared:maven-mapping:jar:3.0.0` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:17`) |
| `org.apache.maven.shared:maven-script-interpreter:jar:1.7` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:37`) |
| `org.apache.maven.shared:maven-shared-incremental:jar:1.1` | [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:13`) |
| `org.apache.maven.shared:maven-shared-utils:jar:3.3.4` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:23`) |
| `org.apache.maven.shared:maven-shared-utils:jar:3.4.2` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:29`) |
| `org.apache.maven.surefire:maven-surefire-common:jar:3.6.1` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:40`) |
| `org.apache.maven.surefire:surefire-api:jar:3.6.1` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:40`) |
| `org.apache.maven.surefire:surefire-booter:jar:3.6.1` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:40`) |
| `org.apache.maven.surefire:surefire-extensions-api:jar:3.6.1` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:40`) |
| `org.apache.maven.surefire:surefire-extensions-spi:jar:3.6.1` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:40`) |
| `org.apache.maven.surefire:surefire-logger-api:jar:3.6.1` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:40`) |
| `org.apache.maven.surefire:surefire-shared-utils:jar:3.6.1` | [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.apache.maven.wagon:wagon-provider-api:jar:3.5.3` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:23`) |
| `org.apache.maven:maven-aether-provider:jar:3.2.5` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:15`) |
| `org.apache.maven:maven-archiver:jar:3.5.2` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:23`) |
| `org.apache.maven:maven-archiver:jar:3.6.2` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:31`) |
| `org.apache.maven:maven-archiver:jar:3.6.4` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `org.apache.maven:maven-archiver:jar:3.6.5` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `org.apache.maven:maven-archiver:jar:3.6.6` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `org.apache.maven:maven-artifact:jar:3.2.5` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:15`) |
| `org.apache.maven:maven-artifact:jar:3.9.11` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `org.apache.maven:maven-builder-support:jar:3.9.11` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `org.apache.maven:maven-core:jar:3.2.5` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:15`) |
| `org.apache.maven:maven-core:jar:3.9.11` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `org.apache.maven:maven-model-builder:jar:3.2.5` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:15`) |
| `org.apache.maven:maven-model-builder:jar:3.9.11` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `org.apache.maven:maven-model:jar:3.2.5` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:15`) |
| `org.apache.maven:maven-model:jar:3.9.11` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `org.apache.maven:maven-plugin-api:jar:3.2.5` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:15`) |
| `org.apache.maven:maven-plugin-api:jar:3.9.11` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `org.apache.maven:maven-repository-metadata:jar:3.2.5` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:15`) |
| `org.apache.maven:maven-repository-metadata:jar:3.9.11` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `org.apache.maven:maven-resolver-provider:jar:3.9.11` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `org.apache.maven:maven-settings-builder:jar:3.2.5` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:15`) |
| `org.apache.maven:maven-settings-builder:jar:3.9.11` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `org.apache.maven:maven-settings:jar:3.2.5` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:15`) |
| `org.apache.maven:maven-settings:jar:3.9.11` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:35`) |
| `org.apache.sshd:sshd-common:jar:2.7.0` | [Apache 2.0 License](https://www.apache.org/licenses/LICENSE-2.0) (parent `org.apache.sshd:sshd:2.7.0`) |
| `org.apache.sshd:sshd-core:jar:2.7.0` | [Apache 2.0 License](https://www.apache.org/licenses/LICENSE-2.0) (parent `org.apache.sshd:sshd:2.7.0`) |
| `org.apache.sshd:sshd-osgi:jar:2.14.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.apache.sshd:sshd-osgi:jar:2.7.0` | [Apache 2.0 License](https://www.apache.org/licenses/LICENSE-2.0) (parent `org.apache.sshd:sshd:2.7.0`) |
| `org.apache.sshd:sshd-sftp:jar:2.14.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.apache.sshd:sshd-sftp:jar:2.7.0` | [Apache 2.0 License](https://www.apache.org/licenses/LICENSE-2.0) (parent `org.apache.sshd:sshd:2.7.0`) |
| `org.apache.velocity.tools:velocity-tools-generic:jar:3.1` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:23`) |
| `org.apache.velocity:velocity-engine-core:jar:2.4` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:33`) |
| `org.apache.velocity:velocity-engine-core:jar:2.4.1` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:33`) |
| `org.apache.velocity:velocity-tools:jar:2.0` | [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.apache.velocity:velocity:jar:1.7` | [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache:apache:4`) |
| `org.apache.xbean:xbean-reflect:jar:3.7` | [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.apache.geronimo.genesis:genesis:2.0`) |
| `org.bouncycastle:bcpkix-jdk18on:jar:1.81` | No resolved POM declaration; review required |
| `org.bouncycastle:bcprov-jdk18on:jar:1.81.1` | No resolved POM declaration; review required |
| `org.bouncycastle:bcutil-jdk18on:jar:1.81.1` | No resolved POM declaration; review required |
| `org.codehaus.mojo.versions:versions-api:jar:2.23.0` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.mojo.versions:versions:2.23.0`) |
| `org.codehaus.mojo.versions:versions-common:jar:2.23.0` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.mojo.versions:versions:2.23.0`) |
| `org.codehaus.mojo.versions:versions-model-report:jar:2.23.0` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.mojo.versions:versions:2.23.0`) |
| `org.codehaus.mojo.versions:versions-model:jar:2.23.0` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.mojo.versions:versions:2.23.0`) |
| `org.codehaus.mojo:build-helper-maven-plugin:jar:3.6.2` | [The MIT License](https://spdx.org/licenses/MIT.txt) |
| `org.codehaus.mojo:versions-maven-plugin:jar:2.23.0` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.mojo.versions:versions:2.23.0`) |
| `org.codehaus.mojo:xml-maven-plugin:jar:1.2.2` | [The Apache Software License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.codehaus.plexus:plexus-archiver:jar:4.10.0` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:18`) |
| `org.codehaus.plexus:plexus-archiver:jar:4.10.4` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:24`) |
| `org.codehaus.plexus:plexus-archiver:jar:4.11.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:25`) |
| `org.codehaus.plexus:plexus-archiver:jar:4.12.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:25`) |
| `org.codehaus.plexus:plexus-archiver:jar:4.14.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:27`) |
| `org.codehaus.plexus:plexus-archiver:jar:4.2.7` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:8`) |
| `org.codehaus.plexus:plexus-archiver:jar:4.9.2` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:17`) |
| `org.codehaus.plexus:plexus-build-api:jar:1.2.0` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:13`) |
| `org.codehaus.plexus:plexus-cipher:jar:2.0` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:8`) |
| `org.codehaus.plexus:plexus-classworlds:jar:2.12.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:25`) |
| `org.codehaus.plexus:plexus-classworlds:jar:2.5.2` | [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:3.3.1`) |
| `org.codehaus.plexus:plexus-classworlds:jar:2.6.0` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:5.1`) |
| `org.codehaus.plexus:plexus-classworlds:jar:2.9.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:20`) |
| `org.codehaus.plexus:plexus-compiler-api:jar:2.15.0` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:17`) |
| `org.codehaus.plexus:plexus-compiler-api:jar:2.17.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:27`) |
| `org.codehaus.plexus:plexus-compiler-javac:jar:2.15.0` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:17`) |
| `org.codehaus.plexus:plexus-compiler-javac:jar:2.17.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:27`) |
| `org.codehaus.plexus:plexus-compiler-manager:jar:2.15.0` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:17`) |
| `org.codehaus.plexus:plexus-compiler-manager:jar:2.17.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:27`) |
| `org.codehaus.plexus:plexus-component-annotations:jar:2.0.0` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:5.1`) |
| `org.codehaus.plexus:plexus-component-annotations:jar:2.1.0` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:5.1`) |
| `org.codehaus.plexus:plexus-component-annotations:jar:2.1.1` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:6.5`) |
| `org.codehaus.plexus:plexus-component-annotations:jar:2.2.0` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:16`) |
| `org.codehaus.plexus:plexus-container-default:jar:2.1.0` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:5.1`) |
| `org.codehaus.plexus:plexus-i18n:jar:1.0-beta-10` | No resolved POM declaration; review required |
| `org.codehaus.plexus:plexus-i18n:jar:1.1.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:24`) |
| `org.codehaus.plexus:plexus-i18n:jar:1.2.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:27`) |
| `org.codehaus.plexus:plexus-interactivity-api:jar:1.1` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:6.5`) |
| `org.codehaus.plexus:plexus-interactivity-api:jar:1.4` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:20`) |
| `org.codehaus.plexus:plexus-interactivity-api:jar:1.5.1` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:24`) |
| `org.codehaus.plexus:plexus-interactivity-api:jar:1.6.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:27`) |
| `org.codehaus.plexus:plexus-interpolation:jar:1.26` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:5.1`) |
| `org.codehaus.plexus:plexus-interpolation:jar:1.27` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:16`) |
| `org.codehaus.plexus:plexus-interpolation:jar:1.28` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:20`) |
| `org.codehaus.plexus:plexus-interpolation:jar:1.29` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:24`) |
| `org.codehaus.plexus:plexus-io:jar:3.2.0` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:5.1`) |
| `org.codehaus.plexus:plexus-io:jar:3.4.2` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:16`) |
| `org.codehaus.plexus:plexus-io:jar:3.5.1` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:18`) |
| `org.codehaus.plexus:plexus-io:jar:3.6.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:24`) |
| `org.codehaus.plexus:plexus-io:jar:3.7.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:27`) |
| `org.codehaus.plexus:plexus-java:jar:1.4.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:20`) |
| `org.codehaus.plexus:plexus-java:jar:1.5.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:20`) |
| `org.codehaus.plexus:plexus-java:jar:1.6.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:27`) |
| `org.codehaus.plexus:plexus-resources:jar:1.4.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:27`) |
| `org.codehaus.plexus:plexus-sec-dispatcher:jar:2.0` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:8`) |
| `org.codehaus.plexus:plexus-utils:jar:3.0.24` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:4.0`) |
| `org.codehaus.plexus:plexus-utils:jar:3.4.2` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:8`) |
| `org.codehaus.plexus:plexus-utils:jar:3.5.1` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:10`) |
| `org.codehaus.plexus:plexus-utils:jar:3.6.0` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:19`) |
| `org.codehaus.plexus:plexus-utils:jar:4.0.0` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:13`) |
| `org.codehaus.plexus:plexus-utils:jar:4.0.1` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:17`) |
| `org.codehaus.plexus:plexus-utils:jar:4.0.2` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.codehaus.plexus:plexus-utils:jar:4.0.3` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.codehaus.plexus:plexus-utils:jar:4.1.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.codehaus.plexus:plexus-velocity:jar:1.2` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:4.0`) |
| `org.codehaus.plexus:plexus-velocity:jar:2.2.0` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:19`) |
| `org.codehaus.plexus:plexus-xml:jar:3.0.0` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:13`) |
| `org.codehaus.plexus:plexus-xml:jar:3.0.1` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:18`) |
| `org.codehaus.plexus:plexus-xml:jar:3.1.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.codehaus.plexus:plexus:27`) |
| `org.codehaus.woodstox:stax2-api:jar:4.2.2` | [The BSD 2-Clause License](http://www.opensource.org/licenses/bsd-license.php) |
| `org.codehaus.woodstox:stax2-api:jar:4.3.1` | [The BSD 2-Clause License](http://www.opensource.org/licenses/bsd-license.php) |
| `org.cyclonedx:cyclonedx-core-java:jar:9.0.5` | [Apache-2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.cyclonedx:cyclonedx-maven-plugin:jar:2.9.1` | [Apache-2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.cyclonedx:cyclonedx-maven-plugin:jar:2.9.3` | [Apache-2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.eclipse.aether:aether-api:jar:1.0.0.v20140518` | [Eclipse Public License, Version 1.0](http://www.eclipse.org/legal/epl-v10.html) (parent `org.eclipse.aether:aether:1.0.0.v20140518`) |
| `org.eclipse.aether:aether-impl:jar:1.0.0.v20140518` | [Eclipse Public License, Version 1.0](http://www.eclipse.org/legal/epl-v10.html) (parent `org.eclipse.aether:aether:1.0.0.v20140518`) |
| `org.eclipse.aether:aether-spi:jar:1.0.0.v20140518` | [Eclipse Public License, Version 1.0](http://www.eclipse.org/legal/epl-v10.html) (parent `org.eclipse.aether:aether:1.0.0.v20140518`) |
| `org.eclipse.aether:aether-util:jar:1.0.0.v20140518` | [Eclipse Public License, Version 1.0](http://www.eclipse.org/legal/epl-v10.html) (parent `org.eclipse.aether:aether:1.0.0.v20140518`) |
| `org.eclipse.angus:angus-activation:jar:2.0.3` | [EDL 1.0](http://www.eclipse.org/org/documents/edl-v10.php) (parent `org.eclipse.angus:angus-activation-project:2.0.3`) |
| `org.eclipse.jdt:ecj:jar:3.42.0` | [EPL-2.0](https://www.eclipse.org/legal/epl-2.0/) |
| `org.eclipse.jdt:org.eclipse.jdt.core:jar:3.42.0` | [EPL-2.0](https://www.eclipse.org/legal/epl-2.0/) |
| `org.eclipse.jetty:jetty-http:jar:9.4.46.v20220331` | [Apache Software License - Version 2.0](http://www.apache.org/licenses/LICENSE-2.0); [Eclipse Public License - Version 1.0](https://www.eclipse.org/org/documents/epl-v10.php) (parent `org.eclipse.jetty:jetty-project:9.4.46.v20220331`) |
| `org.eclipse.jetty:jetty-io:jar:9.4.46.v20220331` | [Apache Software License - Version 2.0](http://www.apache.org/licenses/LICENSE-2.0); [Eclipse Public License - Version 1.0](https://www.eclipse.org/org/documents/epl-v10.php) (parent `org.eclipse.jetty:jetty-project:9.4.46.v20220331`) |
| `org.eclipse.jetty:jetty-security:jar:9.4.46.v20220331` | [Apache Software License - Version 2.0](http://www.apache.org/licenses/LICENSE-2.0); [Eclipse Public License - Version 1.0](https://www.eclipse.org/org/documents/epl-v10.php) (parent `org.eclipse.jetty:jetty-project:9.4.46.v20220331`) |
| `org.eclipse.jetty:jetty-server:jar:9.4.46.v20220331` | [Apache Software License - Version 2.0](http://www.apache.org/licenses/LICENSE-2.0); [Eclipse Public License - Version 1.0](https://www.eclipse.org/org/documents/epl-v10.php) (parent `org.eclipse.jetty:jetty-project:9.4.46.v20220331`) |
| `org.eclipse.jetty:jetty-servlet:jar:9.4.46.v20220331` | [Apache Software License - Version 2.0](http://www.apache.org/licenses/LICENSE-2.0); [Eclipse Public License - Version 1.0](https://www.eclipse.org/org/documents/epl-v10.php) (parent `org.eclipse.jetty:jetty-project:9.4.46.v20220331`) |
| `org.eclipse.jetty:jetty-util-ajax:jar:9.4.46.v20220331` | [Apache Software License - Version 2.0](http://www.apache.org/licenses/LICENSE-2.0); [Eclipse Public License - Version 1.0](https://www.eclipse.org/org/documents/epl-v10.php) (parent `org.eclipse.jetty:jetty-project:9.4.46.v20220331`) |
| `org.eclipse.jetty:jetty-util:jar:9.4.46.v20220331` | [Apache Software License - Version 2.0](http://www.apache.org/licenses/LICENSE-2.0); [Eclipse Public License - Version 1.0](https://www.eclipse.org/org/documents/epl-v10.php) (parent `org.eclipse.jetty:jetty-project:9.4.46.v20220331`) |
| `org.eclipse.jetty:jetty-webapp:jar:9.4.46.v20220331` | [Apache Software License - Version 2.0](http://www.apache.org/licenses/LICENSE-2.0); [Eclipse Public License - Version 1.0](https://www.eclipse.org/org/documents/epl-v10.php) (parent `org.eclipse.jetty:jetty-project:9.4.46.v20220331`) |
| `org.eclipse.jetty:jetty-xml:jar:9.4.46.v20220331` | [Apache Software License - Version 2.0](http://www.apache.org/licenses/LICENSE-2.0); [Eclipse Public License - Version 1.0](https://www.eclipse.org/org/documents/epl-v10.php) (parent `org.eclipse.jetty:jetty-project:9.4.46.v20220331`) |
| `org.eclipse.jgit:org.eclipse.jgit.ssh.apache:jar:5.13.1.202206130422-r` | Eclipse Distribution License (New BSD License) (parent `org.eclipse.jgit:org.eclipse.jgit-parent:5.13.1.202206130422-r`) |
| `org.eclipse.jgit:org.eclipse.jgit.ssh.apache:jar:6.10.1.202505221210-r` | [BSD-3-Clause](https://www.eclipse.org/org/documents/edl-v10.php) (parent `org.eclipse.jgit:org.eclipse.jgit-parent:6.10.1.202505221210-r`) |
| `org.eclipse.jgit:org.eclipse.jgit:jar:5.13.1.202206130422-r` | Eclipse Distribution License (New BSD License) (parent `org.eclipse.jgit:org.eclipse.jgit-parent:5.13.1.202206130422-r`) |
| `org.eclipse.jgit:org.eclipse.jgit:jar:6.10.1.202505221210-r` | [BSD-3-Clause](https://www.eclipse.org/org/documents/edl-v10.php) (parent `org.eclipse.jgit:org.eclipse.jgit-parent:6.10.1.202505221210-r`) |
| `org.eclipse.parsson:parsson:jar:1.1.7` | [Eclipse Public License 2.0](https://projects.eclipse.org/license/epl-2.0); [GNU General Public License, version 2 with the GNU Classpath Exception](https://projects.eclipse.org/license/secondary-gpl-2.0-cp) (parent `org.eclipse.parsson:project:1.1.7`) |
| `org.eclipse.platform:org.eclipse.core.commands:jar:3.12.300` | [Eclipse Public License - v 2.0](https://www.eclipse.org/legal/epl-2.0/) |
| `org.eclipse.platform:org.eclipse.core.contenttype:jar:3.9.600` | [Eclipse Public License - v 2.0](https://www.eclipse.org/legal/epl-2.0/) |
| `org.eclipse.platform:org.eclipse.core.expressions:jar:3.9.400` | [Eclipse Public License - v 2.0](https://www.eclipse.org/legal/epl-2.0/) |
| `org.eclipse.platform:org.eclipse.core.filesystem:jar:1.11.200` | [EPL-2.0](https://www.eclipse.org/legal/epl-2.0/) |
| `org.eclipse.platform:org.eclipse.core.jobs:jar:3.15.600` | [EPL-2.0](https://www.eclipse.org/legal/epl-2.0/) |
| `org.eclipse.platform:org.eclipse.core.resources:jar:3.22.200` | [EPL-2.0](https://www.eclipse.org/legal/epl-2.0/) |
| `org.eclipse.platform:org.eclipse.core.runtime:jar:3.33.100` | [EPL-2.0](https://www.eclipse.org/legal/epl-2.0/) |
| `org.eclipse.platform:org.eclipse.equinox.app:jar:1.7.400` | [EPL-2.0](https://www.eclipse.org/legal/epl-2.0/) |
| `org.eclipse.platform:org.eclipse.equinox.common:jar:3.20.100` | [EPL-2.0](https://www.eclipse.org/legal/epl-2.0/) |
| `org.eclipse.platform:org.eclipse.equinox.preferences:jar:3.11.400` | [EPL-2.0](https://www.eclipse.org/legal/epl-2.0/) |
| `org.eclipse.platform:org.eclipse.equinox.registry:jar:3.12.400` | [EPL-2.0](https://www.eclipse.org/legal/epl-2.0/) |
| `org.eclipse.platform:org.eclipse.osgi:jar:3.23.100` | [EPL-2.0](https://www.eclipse.org/legal/epl-2.0/) |
| `org.eclipse.platform:org.eclipse.text:jar:3.14.300` | [Eclipse Public License - v 2.0](https://www.eclipse.org/legal/epl-2.0/) |
| `org.eclipse.sisu:org.eclipse.sisu.inject:jar:0.3.5` | [Eclipse Public License, Version 1.0](http://www.eclipse.org/legal/epl-v10.html) (parent `org.eclipse.sisu:sisu-inject:0.3.5`) |
| `org.eclipse.sisu:org.eclipse.sisu.inject:jar:0.9.0.M4` | [Eclipse Public License, Version 2.0](https://www.eclipse.org/legal/epl-v20.html) (parent `org.eclipse.sisu:sisu-inject:0.9.0.M4`) |
| `org.eclipse.sisu:org.eclipse.sisu.inject:jar:1.0.0` | [Eclipse Public License, Version 2.0](https://www.eclipse.org/legal/epl-v20.html) (parent `org.eclipse.sisu:sisu-inject:1.0.0`) |
| `org.eclipse.sisu:org.eclipse.sisu.inject:jar:1.1.0` | [Eclipse Public License, Version 2.0](https://www.eclipse.org/legal/epl-v20.html) (parent `org.eclipse.sisu:sisu-inject:1.1.0`) |
| `org.eclipse.sisu:org.eclipse.sisu.plexus:jar:0.3.5` | [Eclipse Public License, Version 1.0](http://www.eclipse.org/legal/epl-v10.html) (parent `org.eclipse.sisu:sisu-plexus:0.3.5`) |
| `org.eclipse.sisu:org.eclipse.sisu.plexus:jar:0.9.0.M2` | [Eclipse Public License, Version 1.0](http://www.eclipse.org/legal/epl-v10.html) (parent `org.eclipse.sisu:sisu-plexus:0.9.0.M2`) |
| `org.eclipse.sisu:org.eclipse.sisu.plexus:jar:0.9.0.M4` | [Eclipse Public License, Version 2.0](https://www.eclipse.org/legal/epl-v20.html) (parent `org.eclipse.sisu:sisu-inject:0.9.0.M4`) |
| `org.eclipse.sisu:org.eclipse.sisu.plexus:jar:1.0.0` | [Eclipse Public License, Version 2.0](https://www.eclipse.org/legal/epl-v20.html) (parent `org.eclipse.sisu:sisu-inject:1.0.0`) |
| `org.eclipse.sisu:org.eclipse.sisu.plexus:jar:1.1.0` | [Eclipse Public License, Version 2.0](https://www.eclipse.org/legal/epl-v20.html) (parent `org.eclipse.sisu:sisu-inject:1.1.0`) |
| `org.flywaydb:flyway-core:jar:12.11.0` | [Apache License, Version 2.0](https://github.com/flyway/flyway/blob/main/README.txt) (parent `org.flywaydb:flyway-parent:12.11.0`) |
| `org.flywaydb:flyway-maven-plugin:jar:12.11.0` | [Apache License, Version 2.0](https://github.com/flyway/flyway/blob/main/README.txt) (parent `org.flywaydb:flyway-parent:12.11.0`) |
| `org.freemarker:freemarker:jar:2.3.34` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.glassfish.jaxb:jaxb-core:jar:4.0.7` | [Eclipse Distribution License - v 1.0](http://www.eclipse.org/org/documents/edl-v10.php) (parent `org.glassfish.jaxb:jaxb-parent:4.0.7`) |
| `org.glassfish.jaxb:jaxb-runtime:jar:4.0.7` | [Eclipse Distribution License - v 1.0](http://www.eclipse.org/org/documents/edl-v10.php) (parent `org.glassfish.jaxb:jaxb-parent:4.0.7`) |
| `org.glassfish.jaxb:txw2:jar:4.0.7` | [Eclipse Distribution License - v 1.0](http://www.eclipse.org/org/documents/edl-v10.php) (parent `org.glassfish.jaxb:jaxb-parent:4.0.7`) |
| `org.graalvm.buildtools:graalvm-reachability-metadata:jar:1.1.18` | [Universal Permissive License Version 1.0](http://oss.oracle.com/licenses/upl) |
| `org.graalvm.buildtools:native-maven-plugin:jar:1.1.18` | [Universal Permissive License Version 1.0](http://oss.oracle.com/licenses/upl) |
| `org.graalvm.buildtools:utils:jar:1.1.18` | [Universal Permissive License Version 1.0](http://oss.oracle.com/licenses/upl) |
| `org.hamcrest:hamcrest-core:jar:1.3` | [New BSD License](http://www.opensource.org/licenses/bsd-license.php) (parent `org.hamcrest:hamcrest-parent:1.3`) |
| `org.hibernate.models:hibernate-models:jar:1.1.2` | [Apache License Version 2.0](http://www.apache.org/licenses/) |
| `org.hibernate.orm:hibernate-core:jar:7.4.15.Final` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.hibernate.orm:hibernate-maven-plugin:jar:7.4.15.Final` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.hibernate.orm:hibernate-reveng:jar:7.4.15.Final` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.immutables:datatype:jar:2.12.1` | [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.immutables:immutables:2.12.1`) |
| `org.iq80.snappy:snappy:jar:0.4` | [Apache License 2.0](http://www.apache.org/licenses/LICENSE-2.0.html) |
| `org.jacoco:jacoco-maven-plugin:jar:0.8.16` | [EPL-2.0](https://www.eclipse.org/legal/epl-2.0/) (parent `org.jacoco:org.jacoco.build:0.8.16`) |
| `org.jacoco:org.jacoco.agent:jar:runtime:0.8.16` | [EPL-2.0](https://www.eclipse.org/legal/epl-2.0/) (parent `org.jacoco:org.jacoco.build:0.8.16`) |
| `org.jacoco:org.jacoco.core:jar:0.8.16` | [EPL-2.0](https://www.eclipse.org/legal/epl-2.0/) (parent `org.jacoco:org.jacoco.build:0.8.16`) |
| `org.jacoco:org.jacoco.report:jar:0.8.16` | [EPL-2.0](https://www.eclipse.org/legal/epl-2.0/) (parent `org.jacoco:org.jacoco.build:0.8.16`) |
| `org.jboss.logging:jboss-logging:jar:3.6.1.Final` | [Apache License 2.0](https://repository.jboss.org/licenses/apache-2.0.txt) |
| `org.jdom:jdom2:jar:2.0.6.1` | No resolved POM declaration; review required |
| `org.jetbrains.kotlin:kotlin-build-tools-api:jar:2.4.21` | [Apache-2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.jetbrains.kotlin:kotlin-build-tools-cri-impl:jar:2.4.21` | [Apache-2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.jetbrains.kotlin:kotlin-build-tools-impl:jar:2.4.21` | [Apache-2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.jetbrains.kotlin:kotlin-compiler-embeddable:jar:2.4.21` | [Apache-2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.jetbrains.kotlin:kotlin-compiler-runner:jar:2.4.21` | [Apache-2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.jetbrains.kotlin:kotlin-daemon-client:jar:2.4.21` | [Apache-2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.jetbrains.kotlin:kotlin-daemon-embeddable:jar:2.4.21` | [Apache-2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.jetbrains.kotlin:kotlin-maven-plugin:jar:2.4.21` | [The Apache Software License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.jetbrains.kotlin:kotlin-project:2.4.21`) |
| `org.jetbrains.kotlin:kotlin-reflect:jar:1.6.10` | [The Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.jetbrains.kotlin:kotlin-script-runtime:jar:2.4.21` | [Apache-2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.jetbrains.kotlin:kotlin-scripting-common:jar:2.4.21` | [Apache-2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.jetbrains.kotlin:kotlin-scripting-compiler-embeddable:jar:2.4.21` | [Apache-2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.jetbrains.kotlin:kotlin-scripting-compiler-impl-embeddable:jar:2.4.21` | [Apache-2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.jetbrains.kotlin:kotlin-scripting-jvm:jar:2.4.21` | [Apache-2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.jetbrains.kotlin:kotlin-stdlib:jar:2.4.21` | [Apache-2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.jetbrains.kotlin:kotlin-tooling-core:jar:2.4.21` | [Apache-2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:jar:1.8.0` | [The Apache Software License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.jetbrains:annotations:jar:26.0.2-1` | [The Apache Software License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.jooq:jooq-codegen-maven:jar:3.21.9` | [Apache License, Version 2.0](https://www.jooq.org/inc/LICENSE.txt) |
| `org.jooq:jooq-codegen:jar:3.21.9` | [Apache License, Version 2.0](https://www.jooq.org/inc/LICENSE.txt) |
| `org.jooq:jooq-meta:jar:3.21.9` | [Apache License, Version 2.0](https://www.jooq.org/inc/LICENSE.txt) |
| `org.jooq:jooq:jar:3.21.9` | [Apache License, Version 2.0](https://www.jooq.org/inc/LICENSE.txt) |
| `org.json:json:jar:20260814` | [Public Domain](https://github.com/stleary/JSON-java/blob/master/LICENSE) |
| `org.jsoup:jsoup:jar:1.10.2` | [The MIT License](https://jsoup.org/license) |
| `org.jsoup:jsoup:jar:1.19.1` | [The MIT License](https://jsoup.org/license) |
| `org.jspecify:jspecify:jar:1.0.0` | [The Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.jspecify:jspecify:jar:1.0.1` | [The Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.liquibase:liquibase-core:jar:5.0.4` | [FSL-1.1-ALv2](https://fsl.software/FSL-1.1-ALv2.template.md) |
| `org.liquibase:liquibase-maven-plugin:jar:5.0.4` | [FSL-1.1-ALv2](https://fsl.software/FSL-1.1-ALv2.template.md) |
| `org.nibor.autolink:autolink:jar:0.6.0` | [MIT License](http://www.opensource.org/licenses/mit-license.php) |
| `org.osgi:org.osgi.service.prefs:jar:1.1.2` | [Apache-2.0](https://opensource.org/licenses/Apache-2.0) |
| `org.osgi:osgi.annotation:jar:8.0.1` | [Apache-2.0](https://opensource.org/licenses/Apache-2.0) |
| `org.ow2.asm:asm-commons:jar:5.0.3` | No resolved POM declaration; review required |
| `org.ow2.asm:asm-commons:jar:9.11.1` | [BSD-3-Clause](https://asm.ow2.io/license.html) |
| `org.ow2.asm:asm-commons:jar:9.7` | [BSD-3-Clause](https://asm.ow2.io/license.html) |
| `org.ow2.asm:asm-commons:jar:9.9.1` | [BSD-3-Clause](https://asm.ow2.io/license.html) |
| `org.ow2.asm:asm-tree:jar:5.0.3` | No resolved POM declaration; review required |
| `org.ow2.asm:asm-tree:jar:9.11.1` | [BSD-3-Clause](https://asm.ow2.io/license.html) |
| `org.ow2.asm:asm-tree:jar:9.7` | [BSD-3-Clause](https://asm.ow2.io/license.html) |
| `org.ow2.asm:asm-tree:jar:9.9.1` | [BSD-3-Clause](https://asm.ow2.io/license.html) |
| `org.ow2.asm:asm:jar:5.0.3` | No resolved POM declaration; review required |
| `org.ow2.asm:asm:jar:9.10` | [BSD-3-Clause](https://asm.ow2.io/license.html) |
| `org.ow2.asm:asm:jar:9.10.1` | [BSD-3-Clause](https://asm.ow2.io/license.html) |
| `org.ow2.asm:asm:jar:9.11.1` | [BSD-3-Clause](https://asm.ow2.io/license.html) |
| `org.ow2.asm:asm:jar:9.7` | [BSD-3-Clause](https://asm.ow2.io/license.html) |
| `org.ow2.asm:asm:jar:9.7.1` | [BSD-3-Clause](https://asm.ow2.io/license.html) |
| `org.ow2.asm:asm:jar:9.8` | [BSD-3-Clause](https://asm.ow2.io/license.html) |
| `org.ow2.asm:asm:jar:9.9.1` | [BSD-3-Clause](https://asm.ow2.io/license.html) |
| `org.reactivestreams:reactive-streams:jar:1.0.3` | [CC0](http://creativecommons.org/publicdomain/zero/1.0/) |
| `org.semver:api:jar:0.9.33` | [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `com.github.jeluard:oss-parent:9`) |
| `org.slf4j:jcl-over-slf4j:jar:1.7.36` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.slf4j:slf4j-api:jar:1.7.36` | [MIT License](http://www.opensource.org/licenses/mit-license.php) (parent `org.slf4j:slf4j-parent:1.7.36`) |
| `org.sonatype.plexus:plexus-build-api:jar:0.0.7` | [Apache Public License 2.0](http://www.apache.org/licenses/LICENSE-2.0) (parent `org.sonatype.spice:spice-parent:15`) |
| `org.sonatype.plexus:plexus-cipher:jar:1.4` | [Apache Public License 2.0](http://www.apache.org/licenses/LICENSE-2.0) (parent `org.sonatype.spice:spice-parent:12`) |
| `org.sonatype.plexus:plexus-sec-dispatcher:jar:1.3` | [Apache Public License 2.0](http://www.apache.org/licenses/LICENSE-2.0) (parent `org.sonatype.spice:spice-parent:12`) |
| `org.sonatype.sisu:sisu-guice:jar:no_aop:3.2.3` | [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) (parent `org.sonatype.sisu.inject:guice-parent:3.2.3`) |
| `org.springframework.boot:spring-boot-buildpack-platform:jar:4.2.0` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| `org.springframework.boot:spring-boot-loader-tools:jar:4.2.0` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| `org.springframework.boot:spring-boot-maven-plugin:jar:4.2.0` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| `org.springframework:spring-aop:jar:7.1.0` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| `org.springframework:spring-beans:jar:7.1.0` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| `org.springframework:spring-context:jar:7.1.0` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| `org.springframework:spring-core:jar:7.1.0` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| `org.springframework:spring-expression:jar:7.1.0` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| `org.tomlj:tomlj:jar:1.0.0` | [The Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.tukaani:xz:jar:1.10` | 0BSD |
| `org.tukaani:xz:jar:1.11` | 0BSD |
| `org.tukaani:xz:jar:1.12` | 0BSD |
| `org.tukaani:xz:jar:1.9` | Public Domain |
| `org.twdata.maven:mojo-executor:jar:2.4.1` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0) (parent `org.twdata.maven:mojo-executor-parent:2.4.1`) |
| `org.vafer:jdependency:jar:2.10` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.vafer:jdependency:jar:2.15` | [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.yaml:snakeyaml:jar:2.2` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `org.yaml:snakeyaml:jar:2.6` | [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt) |
| `oro:oro:jar:2.0.8` | No resolved POM declaration; review required |
| `tools.jackson.core:jackson-core:jar:3.1.4` | [The Apache Software License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) |
| `tools.jackson.core:jackson-core:jar:3.1.8` | [The Apache Software License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) |
| `tools.jackson.core:jackson-databind:jar:3.1.4` | [The Apache Software License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) |
| `tools.jackson.core:jackson-databind:jar:3.1.8` | [The Apache Software License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) |
| `tools.jackson.dataformat:jackson-dataformat-toml:jar:3.1.4` | [The Apache Software License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0.txt) |
| `xml-resolver:xml-resolver:jar:1.2` | No resolved POM declaration; review required |
| `xmlpull:xmlpull:jar:1.1.3.1` | No resolved POM declaration; review required |
