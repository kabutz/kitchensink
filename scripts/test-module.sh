#!/usr/bin/env bash
# SPDX-License-Identifier: AGPL-3.0-or-later
# AI-generated educational example. Not production software.
#
# Runs one module's tests against already-built upstream artifacts instead of rebuilding
# every upstream module with -am. Upstream artifacts are installed into a worktree-local
# repository (target/test-module-repo); the configured Maven repository is only a read-only
# fallback, so other agents' checkouts can never overwrite what this script tests against.
#
# Usage:
#   scripts/test-module.sh [--prepare] <erp-module> [test-pattern]
#
#   --prepare      install the module's upstream modules first (tests skipped), then test
#   test-pattern   passed to surefire -Dtest, for example AssetsServiceTest or 'Assets*Test'
#
# The script refuses (exit 3) when any upstream module's sources, or the root pom, differ
# from the state that was installed, so it cannot test against stale upstream code. Remedy:
# rerun with --prepare, or use ./mvnw -pl <module> -am test.
# Not a replacement for ./mvnw verify: it runs unit/Spring tests of one module only, skips
# JaCoCo, javadoc, packaging and failsafe. See docs/verification-loop.md for when each applies.
set -euo pipefail

prepare=false
if [ "${1:-}" = "--prepare" ]; then prepare=true; shift; fi
module="${1:-}"
pattern="${2:-}"
if [ -z "$module" ] || [ "${module#erp-}" = "$module" ]; then
    echo "usage: scripts/test-module.sh [--prepare] <erp-module> [test-pattern]" >&2
    exit 64
fi

root="$(git rev-parse --show-toplevel)"
cd "$root"
[ -f "$module/pom.xml" ] || { echo "unknown module: $module" >&2; exit 64; }

# Transitive erp-* dependencies of a module, one per line, found in the module poms.
upstream_of() {
    local seen=" " queue="$1" next current dep
    while [ -n "$queue" ]; do
        next=""
        for current in $queue; do
            for dep in $(grep -o '<artifactId>erp-[a-z-]*</artifactId>' "$current/pom.xml" \
                    | sed 's/<[^>]*>//g' | grep -v '^erp-parent$' | grep -vx "$current" || true); do
                case "$seen" in *" $dep "*) ;; *) seen="$seen$dep "; next="$next $dep";; esac
            done
        done
        queue="$next"
    done
    for dep in $seen; do echo "$dep"; done | sort
}

modules="$(upstream_of "$module")"
repo="$root/target/test-module-repo"
stamp="$repo/.stamp-$module"
tail_repo="${MAVEN_REPO_LOCAL_TAIL:-$(./mvnw -o -q help:evaluate -Dexpression=settings.localRepository -DforceStdout 2>/dev/null || true)}"
tail_repo="${tail_repo:-$HOME/.m2/repository}"
if [ -n "${MAVEN_OPTS:-}" ] && printf '%s' "$MAVEN_OPTS" | grep -q 'maven.repo.local='; then
    tail_repo="$(printf '%s' "$MAVEN_OPTS" | sed -n 's/.*maven.repo.local=\([^ ]*\).*/\1/p')"
fi
maven_opts="$(printf '%s' "${MAVEN_OPTS:-}" | sed 's/-Dmaven.repo.local=[^ ]*//')"

# Fingerprint of everything the upstream artifacts are built from, including uncommitted
# and untracked files, so a change on the branch or in the worktree invalidates the install.
fingerprint() {
    {
        sha256sum pom.xml
        for dir in $modules; do
            git ls-files -c -o --exclude-standard -z -- "$dir/pom.xml" "$dir/src" \
                | xargs -0 -r -n1 sh -c '[ -f "$0" ] && sha256sum "$0"' | sort -k2
        done
    } | sha256sum | cut -d' ' -f1
}

mvn_run() {
    MAVEN_OPTS="$maven_opts" ./mvnw -o -B -Djacoco.skip=true \
        "-Dmaven.repo.local=$repo" "-Dmaven.repo.local.tail=$tail_repo" "$@"
}

if [ -n "$modules" ]; then
    if $prepare; then
        list="$(echo "$modules" | paste -sd, -)"
        echo "Installing upstream of $module into $repo: $(echo "$modules" | paste -sd' ' -)"
        mvn_run -q install -DskipTests -Dmaven.javadoc.skip=true -pl "$list"
        mkdir -p "$repo"
        fingerprint > "$stamp"
    elif [ ! -f "$stamp" ] || [ "$(cat "$stamp")" != "$(fingerprint)" ]; then
        {
            echo "REFUSED: the installed upstream modules of $module do not match the current sources"
            echo "(missing or changed: $(echo "$modules" | paste -sd' ' -))."
            echo "Run: scripts/test-module.sh --prepare $module${pattern:+ $pattern}"
            echo "or:  ./mvnw -pl $module -am test"
        } >&2
        exit 3
    fi
fi

args=(-pl "$module" test)
if [ -n "$pattern" ]; then args+=("-Dtest=$pattern" -Dsurefire.failIfNoSpecifiedTests=false); fi
exec env MAVEN_OPTS="$maven_opts" ./mvnw -o -B -Djacoco.skip=true \
    "-Dmaven.repo.local=$repo" "-Dmaven.repo.local.tail=$tail_repo" "${args[@]}"
