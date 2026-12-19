<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# KitchenSink ERP

AI-generated educational example. Not production software. This independent
case study is not endorsed by Apache OFBiz. The organization and data are
fictional.

The repository is a large educational ERP baseline with local workflows across
multiple business domains, but cross-functional posting, reconciliation and
other release requirements remain incomplete. It is **not** a complete or
production ERP. Personas are selectable teaching examples, not authentication;
accounting, tax, payroll and other policies are illustrative. See the
[implementation status](docs/implementation-status.md),
[acceptance matrix](docs/acceptance-matrix.md), [architecture](docs/architecture.md),
[business rules](docs/business-rules.md), [data ownership](docs/data-ownership.md)
and the [data dictionary](docs/data-dictionary.md).

## Build and run

Select a JDK from 25 through 27, then execute:

```sh
./mvnw -B -pl erp-app -am package
./scripts/run.sh
```

The application targets Java 25 bytecode without preview features. The Maven
runtime guard accepts JDKs 25 through 27. The default launcher runs the
packaged JPMS distribution and binds to loopback; a classpath-only IDE launch
does not verify the canonical module path.

On Windows use `mvnw.cmd -B -pl erp-app -am package` and `scripts\run.cmd`.
The application listens on `http://127.0.0.1:8080/`; pass `--server.port=8081` to the launch
script to change the port. The distribution is assembled at
`erp-app/target/distribution/` and its own `scripts/` directory can be used
independently. It contains ordinary module jars and bundled Bootstrap 5.3.8;
its license is in `scripts/BOOTSTRAP-LICENSE.txt`. The third-party dependency
license review remains in progress; do not publish affected binary
distributions until the release blockers in
[THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md) are resolved.

For the full release gate, run `./mvnw -B clean verify` (Windows:
`mvnw.cmd -B clean verify`). On revision `1520560`, the latest Java 25 root run
took 25:09 and 12/13 packaged tests passed; the remaining
`DistributionIT.pricingQuotePersistsAcrossRestart` timed out after the
preceding Storefront scenario. Its isolated retry passed, but the full gate
remains failed. See the [acceptance matrix](docs/acceptance-matrix.md). The
local `package` command above is for launching the app, not a release
verification.

What runs when: agents run focused tests per issue; a nightly GitHub Actions run does the
full `./mvnw -B verify` (plus license and Python checks) only when a build input changed
since the last success; a manual full run is needed only for release candidates. See
[Nightly verification](docs/nightly-verification.md).

The app stores its H2 file in the repository's `data/` directory when run from
the build; a separately relocated distribution stores it in its own `data/`
directory. Ordinary startup does not seed demo data. For an explicit local
dataset, choose the `admin` persona, open `/demo-data`, choose Small or Standard,
and submit the form. Small creates 1,200 SKUs, 800 customers and 60 suppliers;
Standard creates 12,000 SKUs, 8,000 customers and 600 suppliers. Both have
curated examples, not full financial history; see the
[Demo Data module guide](erp-demo-data/README.md).

Stop the app before backing up or resetting its database. The guarded reset is
`./scripts/reset-demo.sh --confirm` (Windows: `scripts\reset-demo.cmd --confirm`);
it targets the resolved default demo database, not a separately configured
datasource. Maven clean does not remove the repository's `data/` directory.
Only one application instance may use the same H2 file. See the detailed
[operator guide](docs/operator-guide.md) for seed, backup, restore and recovery
instructions.

All write forms use CSRF protection; authorization is deliberately only a
local role check. Exposing the server on a network is unsafe. The server
logs a warning if `server.address` is changed from the loopback default.

Spring Boot 4.2.0, Java 25, Maven Wrapper 3.9.11, H2 2.5.252,
Flyway 12.11.0 and JaCoCo 0.8.16 are used. Build and tests may download
dependencies; the running application requires no external services. For
Maven reactor and JPMS boundaries, module ownership, test commands, migrations
and Javadoc, see the [developer guide](docs/developer-guide.md). Business
workflows and screens are covered by the [user guide](docs/user-guide.md).

This repository and its launcher were exercised on macOS 26.7.3 / Apple
silicon with Amazon Corretto 25.0.4.1 and Maven 3.9.11. Windows launch commands
are provided, but Windows runtime verification is not claimed by this
documentation update.

## License

KitchenSink ERP is licensed under the GNU Affero General Public License,
version 3 or, at your option, any later version. SPDX identifier:
`AGPL-3.0-or-later`.

KitchenSink ERP is an AI-generated educational application intended for
learning, experimentation, software architecture, design patterns and
refactoring. You are welcome to use it in courses, workshops, research and
software projects, subject to the AGPL.

The software is provided without warranty and has not been validated or
certified for production use. Improvements and contributions back to the
[original project](https://github.com/kabutz/kitchensink) are encouraged.
See [LICENSE](LICENSE) for the complete license terms.

The About page offers the corresponding source through
`erp.license.corresponding-source-url`, which defaults to the project
repository `https://github.com/kabutz/kitchensink` in
`erp-app/src/main/resources/application.properties`. Deployments override
it, for example with `--erp.license.corresponding-source-url=<URL>`, to an
absolute HTTP(S) URL offering the source corresponding to the deployed
version; an explicitly blank value shows the offer as unconfigured. Do not
leave modified deployments pointing at an unrelated upstream revision. The application serves the full license at
`/license`. Under AGPL section 13, modified versions that support remote
network interaction must offer their corresponding source to those users
under the conditions of the license. A source archive must include the
build scripts and other material constituting Corresponding Source.

## Agent development

The eight implementation roles are defined in [the agent specifications](specs/agents/README.md)
and use [the issue dispatcher and safe home lifecycle](README-automatic-assignment.md).
New overall requirements go to [the Architect](specs/agents/00-architect.md), who records them
in [`specs/requirements`](specs/requirements/README.md) for Planning to break into issues.
Independent QA is role `qa`, spec `03-qa.md`, ownership `agent:qa`, parking branch
`feature/qa` and worktree `kitchensink-qa`; its port remains 8082. Existing QA
issues, tests and responsibilities keep their identities. The [rename rollout](docs/planning/qa-role-rename-rollout.md)
coordinates the post-merge GitHub/Mac cutover with the separately supplied Docker v7 package.
