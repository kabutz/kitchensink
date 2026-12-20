<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Third-party corresponding-source availability evidence

AI-generated educational example. Not production software.

**Evidence baseline:** `d3b79a94c470da0010d82ae53595d816b972dd3f`.
This technical report records source and replacement evidence for issue #309;
it is not a legal opinion, source-offer conclusion, or binary-release
clearance. Owner/legal decisions remain with #310 and #311. Binary SHA-256
values reference the [runtime artifact inventory](third-party-runtime-notices.md).
This repository-side report does not alter application packaging or distribute
third-party source files.

## Project source archive

Ran the exact-commit helper:

```text
./scripts/create-source-archive.sh d3b79a94c470da0010d82ae53595d816b972dd3f target/kitchensink-erp-source-d3b79a9.tar.gz
```

The archive SHA-256 is
`6999fab31e7ef711ace7026897065b6f5737adada0b1803ec5ef348573b57120`; it has
2,206 entries, including the root POM, `mvnw`, the archive helper, and notices.
It contains no `.git`, `target`, or H2 database files. After extraction,
`./mvnw -B -version` returned Maven 3.9.11 and Java 25.0.5.1 with exit status 0;
Jansi printed a nonfatal warning because its native library could not map from
`/tmp` in this environment.

This is a Git archive of project-owned files only. It does not include third-
party Maven source JARs, build those dependencies, publish an archive, or
configure `erp.license.corresponding-source-url`. The root
[baseline README](https://github.com/kabutz/kitchensink/blob/d3b79a94c470da0010d82ae53595d816b972dd3f/README.md#license)
says that property is unconfigured by default;
this archive is not itself a third-party source offer.

## Exact source artifacts and correspondence checks

The Maven source JARs passed `unzip -tq`; upstream tag archives passed
`tar -tzf`. Hashes below identify the downloaded source artifacts.

### H2 `com.h2database:h2:2.5.252`

- Runtime JAR SHA-256: `90b11dc413da82070ef15fc943282c1408e6ffd34fa68998335fea8603b5ff20`.
- [`h2-2.5.252-sources.jar`](https://repo.maven.apache.org/maven2/com/h2database/h2/2.5.252/h2-2.5.252-sources.jar)
  SHA-256: `ff3d277f962df614283d0a754949eea1e4685ed645f603a590f19c5dbbdb83b3`.
- [`version-2.5.252` source tag](https://github.com/h2database/h2database/tree/version-2.5.252)
  archive SHA-256: `8dbbc6c12551299fb0c4ea418c2ba26bfe25e328dbafcbcc1359a3f35c72c954`;
  it contains `h2/mvnw` and `h2/pom.xml`.
- `org/h2/engine/Database.java` is byte-identical between source JAR and tag:
  SHA-256 `ed4e74f327ebe004a59d71979b3e73b8ed7d034e26257157c58bbfe6e1d1ffca`.

### Logback `logback-classic` / `logback-core:1.6.6`

- Runtime JAR SHA-256: classic
  `5230217ccba7a9d31dda1dd878e5606037a7972282c7d3f8eac1efa80e9463d9`;
  core `5458415d5d58a97ab670632f9b2bdac2d6f7e0e11455b45dd4e64e90d12670ab`.
- Published source JAR SHA-256: classic
  `e3a8a1a00701c54f0b23c2c1427c307e9481da6c0696a7abf3a38a77322288d0`;
  core `2da2e76aa79f98770ffba58311b495e0e710b8bc6f46504249d039262668fe96`.
- [`v_1.6.6` source tag](https://github.com/qos-ch/logback/tree/v_1.6.6)
  archive SHA-256: `ef49e7d407e9f0b4ab2454b18d8668a7c0b9d95bf52f8692a4e87069f2b08a4f`;
  the tag includes its Maven reactor POMs. `Logger.java` matches after CRLF-to-LF
  normalization (SHA-256 `d403dbba46653feb8d6e5c339c42a5abf412a382056915e9a271b1b6f4c88812`);
  the source JAR uses CRLF.
- The classic module declares static `jakarta.mail` and `jakarta.servlet`
  requirements. Those optional modules are absent from this runtime inventory;
  a full upstream Maven build and LGPL section 6 replacement procedure were not
  run.

### Jakarta Annotations `jakarta.annotation-api:3.0.0`

- Runtime JAR SHA-256: `b01f55552284cfb149411e64eabca75e942d26d2e1786b32914250e4330afaa2`.
- Published source JAR SHA-256:
  `142dfd2343429df2aac3e1cfacfacc21c8393112c0e0280d3628648d9b612470`.
- [`3.0.0` source tag](https://github.com/jakartaee/common-annotations-api/tree/3.0.0)
  archive SHA-256: `d076d0b1990fc63fc7ad09cdad7cde8cd0c3b0c217c029f322b9af7527c2e06b`;
  it contains the `api` and `spec` Maven POMs. `Generated.java` is byte-identical
  between source JAR and tag (SHA-256
  `8d60777451e665d8c9f823855a63976a48e0d00ea9a47fa93d4c961a3da7c928`).

### Tomcat embedded core `tomcat-embed-core:11.0.27`

- Runtime JAR SHA-256: `b71785ff101c0df501064b3e3b8c4a02e4f9cc3047a7fa686c41fc4edc2f0cb4`.
- Published source JAR SHA-256:
  `fba983798ef5fa1a50f344e9432792efd4c8e8845cc2e6660a641ba869156cd5`.
- [`11.0.27` source tag](https://github.com/apache/tomcat/tree/11.0.27)
  archive SHA-256: `4f2d83c8dcc9c1924a64dbbfd06d9932dfe5b56806905e2c2dd1f30952cfe511`;
  it includes `BUILDING.txt` and Ant `build.xml` files.
- The binary and source JAR each contain 58 `.xsd`/`.dtd` resources: 57 under
  `jakarta/servlet/resources/` plus Tomcat's separate
  `org/apache/tomcat/util/modeler/mbeans-descriptors.dtd`. The prior 57-file
  notice scan covers only the Jakarta resource directory. All 58 files match
  between the runtime JAR, source JAR, and versioned tag after CRLF-to-LF
  normalization; the comparison found zero mismatches. For example,
  `web-app_6_1.xsd` has normalized SHA-256
  `fe7301ab28ebf2debed9159276c05c8ff819573e45c5118236cde90524b669a9`.

### Bootstrap WebJar `org.webjars:bootstrap:5.3.8`

- Runtime JAR SHA-256: `8d3dbf15d315cf9a32656cc17b5ec42e7c77479550e6a1afcd1ea0c18c7846df`.
- Maven Central returned HTTP 404 for the WebJar's `-sources.jar` classifier
  on 2026-12-15. The exact
  [`v5.3.8` upstream source tag](https://github.com/twbs/bootstrap/tree/v5.3.8)
  archive SHA-256 is `e48d2bb45df830b6f70e2fb5a592f07f8f892dcbd3eb33245a48593cc59aa6dd`;
  it contains `package.json` and `package-lock.json` build inputs.
- WebJar and tag files are byte-identical: `css/bootstrap.min.css`
  (`d85327d99c7a3ee1f9b5d0500d1370acea3ad2db39c163c2f51f232baedbdede`),
  `js/bootstrap.bundle.min.js`
  (`e4fd49181388c48ec5040bd3fe66f57c29c8e67fcd8502b3354b96ec7ab47cc7`),
  its source map
  (`c61123e58cc0a4b65d737ba070c485911b3dbec6d7b802bdf6628395abd9c08b`),
  `scss/_reboot.scss`
  (`4674951b6c17255435b3381cc17e3c0066271fc1b36e4f7e62f62c0c5ca48534`),
  and vendored `scss/vendor/_rfs.scss`
  (`26c40fac6306150359f8b0afdb946ffeb58723f7d7d64a186dab385bd756d834`).
- The package lock pins Popper `@popperjs/core:2.11.8` with integrity
  `sha512-P1st0aksCrn9sGZhp8GMYwBnQsbvAWsZAX44oXNNvLHGqAOcoVxmjZiohstwQ7SqKnbR47akdNi+uleWD8+g6A==`;
  the downloaded npm tarball SHA-256 is
  `8e09bdfa912035668e62cea61321bce27cbd011b85672055db25d271bd63af49`. The
  embedded source-map payload `package/lib/popper.js` matched the upstream
  file after normalizing its final newline (normalized SHA-256
  `24263c9d2dad6c3aaf208b58ac10994dbb3a83bb0e2e81297a17d0015ed7f6fc`). The
  Bootstrap tag identifies RFS 10.0.0
  and a manual Normalize.css fork. `_reboot.scss` is exact, but the original
  Normalize.css version/commit is not identified; its separate historical
  provenance remains unverified.

## Local module-path replacement smoke test

The current distribution uses a flat `lib/` directory and
`scripts/run.sh` launches it with `java --add-modules ALL-MODULE-PATH
--module-path <lib> --module org.kitchensink.erp.app/...`. A private copy of
the pre-existing local distribution was used because the fresh current package
is blocked as described below. Its H2, Logback and Bootstrap JAR hashes match
the runtime inventory above.

In that copy, small marker changes compiled from H2 `Database.java` and
Logback `Logger.java` were patched into their corresponding JARs, and a marker
was added to Bootstrap CSS. The named-module app started and restarted against
the same file-based H2 database; after restart `/health` returned `UP`, and the
modified CSS was served. H2 Shell reported 67 `SQL` history rows, one `TABLE`
metadata row, 68 successful rows total, and latest version `25001`. This
establishes that these replacement files can be resolved from this flat module
path and that the H2 data file remained readable. It is not a full upstream
dependency build, full corresponding-source verification, LGPL relinking
demonstration, or release test of the current application SHA.

## Current-build limitation and remaining evidence

At this baseline, `./mvnw -B -pl erp-app -am package` failed in
`ModuleRegistrationConsistencyTest.currentRegistrationMatchesDocumentedGraph`
after 71/72 `erp-app` unit tests passed; prerequisite modules passed. The
failure is specifically that `erp-acceptance-tests/src/main/java/module-info.java`
requires `accounting`, `crm`, `foundation`, `fulfillment`, `inventory`,
`payables`, `platform`, `pricing`, `procurement`, `receivables`, and `sales`,
while the Core-owned `docs/module-dependencies.md` row lists only `app, catalog`.
The test correctly stops packaging; this issue does not edit that graph. A
fresh `d3b79a9` distribution and Failsafe acceptance run were therefore not
produced.

The source checks were targeted, not a full reproducible build of every
dependency. A full Logback source build, resolution of its optional modules,
Tomcat Java source correspondence beyond the 58 XML resources, and the exact
Normalize.css fork version remain unverified. Bootstrap WebJar files beyond
the listed payload/source-map paths were not exhaustively compared. Existing
named-module entity, retry/rollback, and persistence regression sources are not
pass results for this revision; they were not run because packaging stopped at
the graph test. No legal conclusion is made about source sufficiency, license
compatibility, deployment installation instructions, or whether the
configured source URL satisfies an offer obligation. Those decisions remain
in #310/#311.