<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Which verification command to run

AI-generated educational example. Not production software. Measurements: [verification-loop-report.md](verification-loop-report.md).

| Situation | Command | Typical time (erp-assets) |
| --- | --- | ---: |
| Iterating on one module, upstream unchanged | `scripts/test-module.sh <module> [TestPattern]` | 10 s |
| First run, or after upstream sources changed | `scripts/test-module.sh --prepare <module> [TestPattern]` | 13 s |
| Your issue changes upstream modules, or you want the reactor's view | `./mvnw -o -pl <module> -am test -Dtest=<Pattern> -Dsurefire.failIfNoSpecifiedTests=false` | 15 s |
| Before submitting a PR: the whole module, with JaCoCo | `./mvnw -o -pl <module> -am verify` | 30 to 60 s |
| Shared foundation, Maven/JPMS, migrations, startup, distribution, cross-module contracts | full `./mvnw -B verify` (Integration/CI) | about 16 min |

`scripts/test-module.sh` installs upstream modules into the worktree-local `target/test-module-repo` (the normal Maven
repository is only a read-only fallback), skips JaCoCo (`-Djacoco.skip=true`), and exits 3 if any upstream source or the
root pom changed since `--prepare`. It never replaces `verify`: coverage, javadoc, packaging and the acceptance tests
only run in `verify`. Proposed wording for `AGENTS.md` section 7 (owner decision): "Use `scripts/test-module.sh` for
inner-loop runs; the PR evidence must come from `-am test` or `verify` as the table requires."

## Demo data

The normal build, and so every row above, loads only the test-only TINY demo size. Tests that seed Small or Medium are tagged
`slow`; run them with `./mvnw -B -Pslow ...` (the nightly run does). The `erp-demo-data` module's default test time fell from
about 195 s to 17.6 s.
