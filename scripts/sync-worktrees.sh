#!/usr/bin/env bash
# SPDX-License-Identifier: AGPL-3.0-or-later
# AI-generated educational example. Not production software.
# Fast-forward clean implementation and Architect parking branches from origin/master only.
# Compatible with macOS Bash 3.2 and Linux; no sibling directory assumptions.
set -euo pipefail

usage() {
    cat <<'HELP'
Usage: scripts/sync-worktrees.sh [--current | CHECKOUT ...]
Without arguments, inspect all worktrees registered in the current repository.
--current inspects only this checkout (also suitable for a Docker clone).
Explicit paths may name linked worktrees or independent clones.
Only clean feature/<implementation-role> and feature/architect parking branches
can advance.
Planning, issue branches, dirty/detached/unrecognized checkouts and homes with
unique commits are preserved and reported. No switching, commits, pushes or
updates to master. Eligible homes fetch origin/master and fast-forward only.
Skips exit successfully; invalid paths, fetch or fast-forward failures exit 1.
HELP
}

sync_checkout() {
    local dir=$1 root branch baseline head operation status
    if ! root=$(git -C "$dir" rev-parse --show-toplevel 2>/dev/null); then
        printf 'ERROR: Not a working checkout: %s\n' "$dir" >&2
        return 1
    fi
    branch=$(git -C "$root" symbolic-ref --quiet --short HEAD || true)
    case "$branch" in
        feature/planning) printf 'SKIP %s: independent planning branch\n' "$root"; return ;;
        issue/*) printf 'SKIP %s: active issue branch %s\n' "$root" "$branch"; return ;;
        feature/core|feature/ui|feature/qa|feature/finance|feature/logistics|feature/manufacturing|feature/operations|feature/integration|feature/architect) ;;
        *) printf 'SKIP %s: not an implementation home branch (%s)\n' "$root" "${branch:-detached HEAD}"; return ;;
    esac
    if ! status=$(git -C "$root" status --porcelain --untracked-files=all); then
        printf 'ERROR %s: could not inspect worktree status\n' "$root" >&2
        return 1
    fi
    if [[ -n $status ]]; then
        printf 'SKIP %s: dirty worktree\n' "$root"
        return
    fi
    for operation in MERGE_HEAD CHERRY_PICK_HEAD REVERT_HEAD rebase-merge rebase-apply sequencer; do
        # --git-path is relative to the checkout on older Git versions.
        if (cd "$root" && test -e "$(git rev-parse --git-path "$operation")"); then
            printf 'SKIP %s: Git operation in progress (%s)\n' "$root" "$operation"
            return
        fi
    done
    # Fetch only the integrated baseline; leave local master and agent refs alone.
    if ! git -C "$root" fetch --no-tags origin refs/heads/master:refs/remotes/origin/master; then
        printf 'ERROR %s: could not fetch origin/master\n' "$root" >&2
        return 1
    fi
    baseline=$(git -C "$root" rev-parse refs/remotes/origin/master)
    head=$(git -C "$root" rev-parse HEAD)
    if [[ $head == "$baseline" ]]; then
        printf 'UNCHANGED %s: %s already at origin/master\n' "$root" "$branch"
    elif git -C "$root" merge-base --is-ancestor "$head" "$baseline"; then
        # Fetch can take time; do not advance a checkout changed meanwhile.
        if [[ $(git -C "$root" symbolic-ref --quiet --short HEAD || true) != "$branch" ||
              $(git -C "$root" rev-parse HEAD) != "$head" ]]; then
            printf 'SKIP %s: checkout changed during synchronization\n' "$root"
            return
        fi
        if ! status=$(git -C "$root" status --porcelain --untracked-files=all); then
            printf 'ERROR %s: could not recheck worktree status\n' "$root" >&2
            return 1
        fi
        if [[ -n $status ]]; then
            printf 'SKIP %s: dirty worktree after fetch\n' "$root"
            return
        fi
        if ! git -C "$root" merge --ff-only --no-edit "$baseline"; then
            printf 'ERROR %s: fast-forward failed; inspect without resetting\n' "$root" >&2
            return 1
        fi
        printf 'UPDATED %s: %s fast-forwarded to origin/master\n' "$root" "$branch"
    elif git -C "$root" merge-base --is-ancestor "$baseline" "$head"; then
        printf 'SKIP %s: %s is ahead of origin/master; preserve unique commits\n' "$root" "$branch"
    else
        printf 'SKIP %s: %s is divergent from origin/master; preserve unique commits\n' "$root" "$branch"
    fi
}

case "${1:-}" in
    -h|--help) usage; exit 0 ;;
    --current)
        [[ $# == 1 ]] || { usage >&2; exit 1; }
        set -- "$(git rev-parse --show-toplevel)" ;;
    --*) usage >&2; exit 1 ;;
esac

result=0
if [[ $# -gt 0 ]]; then
    for dir in "$@"; do
        sync_checkout "$dir" || result=1
    done
else
    # NUL-delimited paths preserve spaces, tabs and quoted/non-ASCII names.
    # Capture discovery first so errors do not look like an empty successful run.
    inventory=$(mktemp)
    trap 'rm -f -- "$inventory"' EXIT
    if git worktree list --porcelain -z > "$inventory" 2>/dev/null; then
        while IFS= read -r -d '' field; do
            case "$field" in
                'worktree '*) sync_checkout "${field#worktree }" || result=1 ;;
            esac
        done < "$inventory"
    else
        # Older macOS Git has no -z. Spaces are literal in porcelain paths;
        # C-quoted exceptional paths must never be evaluated as shell input.
        git -c core.quotePath=false worktree list --porcelain > "$inventory"
        while IFS= read -r field; do
            case "$field" in
                'worktree "'*)
                    printf 'SKIP %s: quoted path requires explicit checkout argument with this Git version\n' "${field#worktree }" ;;
                'worktree '*)
                    dir=${field#worktree }
                    if ! git -C "$dir" rev-parse --show-toplevel >/dev/null 2>&1; then
                        printf 'SKIP %s: exceptional path requires explicit checkout argument with this Git version\n' "$dir"
                    else
                        sync_checkout "$dir" || result=1
                    fi ;;
            esac
        done < "$inventory"
    fi
fi
exit "$result"
