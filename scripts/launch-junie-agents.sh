#!/bin/bash
# SPDX-License-Identifier: AGPL-3.0-or-later
# Launch independent KitchenSink agents in macOS Terminal.app windows.
# Install as scripts/launch-junie-agents.sh. Compatible with macOS Bash 3.2.
set -euo pipefail

fail() { printf 'ERROR: %s\n' "$*" >&2; exit 1; }
usage() {
    cat <<'HELP'
Usage: scripts/launch-junie-agents.sh [--dry-run] [role ...]
Roles: core ui qa finance logistics manufacturing operations integration
Without roles, launches all eight. Planning is deliberately excluded.
Pause existing IDE agents before running. Dry-run makes no changes.
HELP
}

# Resolve paths relative to this script, independent of the caller's directory.
script_dir=$(cd -P -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
script="$script_dir/$(basename -- "${BASH_SOURCE[0]}")"
root=$(cd -P -- "$script_dir/.." && pwd)
parent=$(dirname -- "$root")

role_spec() {
    case "$1" in
        core)          echo 01-core-commercial.md ;;
        ui)            echo 02-ui.md ;;
        qa)            echo 03-qa.md ;;
        junie-qa) fail "Role junie-qa was renamed to qa; use qa after the coordinated QA cutover" ;;
        finance)       echo 04-finance.md ;;
        logistics)     echo 05-logistics.md ;;
        manufacturing) echo 06-manufacturing.md ;;
        operations)    echo 07-operations.md ;;
        integration)   echo 08-integration.md ;;
        *) return 1 ;;
    esac
}

common_dir() {
    # --git-common-dir can be relative to the worktree root.
    (cd -P -- "$1" && cd -P -- "$(git rev-parse --git-common-dir)" && pwd)
}

worktree() { printf '%s/kitchensink-%s\n' "$parent" "$1"; }

validate_role() {
    local role=$1 dir spec branch file actual
    spec=$(role_spec "$role") || fail "Unknown role: $role"
    dir=$(worktree "$role")
    [[ -d "$dir" ]] || fail "Missing worktree: $dir"
    actual=$(git -C "$dir" rev-parse --show-toplevel) || fail "Not a Git worktree: $dir"
    [[ $(cd -P -- "$actual" && pwd) == $(cd -P -- "$dir" && pwd) ]] || fail "Wrong Git root: $dir"
    [[ $(common_dir "$dir") == "$common" ]] || fail "Different Git repository: $dir"
    branch=$(git -C "$dir" symbolic-ref --quiet --short HEAD) || fail "Detached HEAD: $dir"
    case "$branch" in
        "feature/$role"|issue/*) ;;
        *) fail "$role is on unexpected branch $branch; inspect manually" ;;
    esac
    for file in AGENTS.md specs/agents/00-shared-contract.md "specs/agents/$spec" scripts/assign-issue.sh; do
        [[ -r "$dir/$file" ]] || fail "Missing $file in $dir"
    done
    [[ -x "$dir/scripts/assign-issue.sh" ]] || fail "Dispatcher is not executable in $dir"
    if [[ -n $(git -C "$dir" status --porcelain) ]]; then
        printf 'WARNING: %s has uncommitted changes; preserve and inspect them before continuing.\n' "$role" >&2
    fi
}

startup_prompt() {
    local role=$1 spec
    spec=$(role_spec "$role")
    cat <<PROMPT
You are the KitchenSink ERP $role agent. Your dedicated worktree is $(worktree "$role").
Read AGENTS.md, specs/agents/00-shared-contract.md and specs/agents/$spec in their entirety. Follow the latest repository policy, including any maintenance hold. Do not override it with this prompt.
Inspect Git status, existing assignments, issue branches and requested PR corrections. Preserve all existing work; never switch or overwrite another agent's worktree. Recover the existing local/remote implementation branch for a verified incomplete active assignment belonging to your role before claiming another; inspect assignment comments and exact PR heads, and never create duplicate work. Before new work, inspect actionable feedback on your own issues. If your active slot is empty and an exact-head correction is outstanding, run ./scripts/assign-issue.sh $role <issue-number> --resume; no Planning or owner authorization is required. The dispatcher reuses an open PR branch, starts merged-PR corrections from current origin/master, and tries to recover closed-unmerged PR heads; --fresh --evidence TEXT is required before fresh fallback if commits are unavailable. Use --complete --evidence TEXT only when acceptance is satisfied in master and no branch/open PR remains. If the branch is ambiguous, dirty, divergent or checked out elsewhere, stop and preserve it.
If no eligible correction exists, run ./scripts/assign-issue.sh $role --next from the worktree root. A blocked correction does not prevent unrelated ready work. Follow dispatcher instructions; do not claim issues by editing labels yourself. Fetch origin and start each independent issue from verified origin/master, not a prior issue branch. Re-read applicable instructions after switching branches.
Implement only the assigned issue. Preserve AGPL-3.0-or-later licensing, AI provenance, module boundaries and the educational baseline. Run the required license checks and appropriate Java 25 Maven tests. Commit and push only your assigned issue branch, submit a PR against master and update the status according to repository policy. Never merge into master, force-push or approve your own PR.
Before executing synchronization, fetch origin/master and verify the local script matches its integrated blob. A preserved home may contain an unsafe legacy script. If it differs, use the external temporary-file procedure in AGENTS.md section 13; never run the old script to update itself. Read current operating instructions directly from origin/master if the home cannot fast-forward.
Once all issue changes are committed/pushed, the PR is submitted and the issue is status:review, confirm a clean worktree, return to permanent home feature/$role (a parking branch, not an implementation branch), then run ./scripts/sync-worktrees.sh --current to fetch origin/master and fast-forward where possible. Prioritize requested review corrections at safe checkpoints; when the active slot is empty, use --resume without waiting for Planning or owner authorization. Update the existing open PR, start merged-PR corrections from latest origin/master, and recover closed-unmerged PR heads before a fresh fallback. If commits are unrecoverable, only use --fresh --evidence TEXT when scope is established; if master already satisfies acceptance, use --complete --evidence TEXT. If a correction remains blocked, leave its status/history intact and dispatch unrelated ready work. Synchronization skips dirty/active issue/divergent homes and planning; never create merge commits, force-push or hard-reset. Preserve any unique home commits. Maintain QA independence and integration ownership as applicable to your role.
Continue until there is no ready independent work, a maintenance hold applies, a safety or permission blocker prevents progress, or the owner instructs you to stop. If no work is ready, report it and remain on home feature/$role with a clean working tree; do not poll continuously or invent work.
PROMPT
}

command -v git >/dev/null || fail 'git is required'
[[ -d "$root" ]] || fail 'Cannot resolve the launcher checkout'
# A migrated linked worktree may hold the canonical launcher before local master
# advances. Keep sibling discovery relative to that checkout, not its basename.
common=$(common_dir "$root") || fail 'Cannot resolve shared Git directory'

# Internal worker: a separate invocation in each interactive terminal.
# The lock is held for the lifetime of this launcher-managed Junie process.
# It does not detect agents launched independently in an IDE or another shell.
if [[ ${1:-} == --worker ]]; then
    [[ $# == 3 ]] || fail 'Invalid worker invocation'
    role=$2
    junie=$3
    validate_role "$role"
    [[ -x "$junie" ]] || fail "Junie executable unavailable: $junie"
    lock="$common/kitchensink-junie-$role.lock"
    mkdir -- "$lock" 2>/dev/null || fail "Role already launched or stale lock: $lock (inspect before removing)"
    trap 'rm -f -- "$lock/pid"; rmdir -- "$lock"' EXIT
    trap 'exit 130' INT
    trap 'exit 143' TERM
    trap 'exit 129' HUP
    printf '%s\n' "$$" > "$lock/pid"
    cd -- "$(worktree "$role")"
    printf '\nKitchenSink — %s | %s\n\n' "$role" "$PWD"
    "$junie" --project "$PWD" --prompt "$(startup_prompt "$role")"
    exit $?
fi

all_roles=(core ui qa finance logistics manufacturing operations integration)
roles=()
role_count=0
dry_run=false
while [[ $# -gt 0 ]]; do
    case "$1" in
        --dry-run) dry_run=true ;;
        -h|--help) usage; exit 0 ;;
        *) role_spec "$1" >/dev/null || fail "Unknown argument: $1"
           # Reject duplicate roles before opening any windows.
           if [[ $role_count -gt 0 ]]; then
               for existing in "${roles[@]}"; do
                   [[ "$existing" != "$1" ]] || fail "Duplicate role: $1"
               done
           fi
           roles+=("$1")
           role_count=$((role_count + 1)) ;;
    esac
    shift
done
if [[ $role_count -eq 0 ]]; then roles=("${all_roles[@]}"); fi

# Validate every requested worktree before opening the first window.
for role in "${roles[@]}"; do
    validate_role "$role"
    lock="$common/kitchensink-junie-$role.lock"
    [[ ! -e "$lock" ]] || fail "Existing launcher lock: $lock; inspect before restarting"
    printf '%-14s %s\n' "$role" "$(worktree "$role")"
done
if $dry_run; then
    printf '\nDry run: no windows opened, no issues assigned, no Git changes.\n'
    exit 0
fi

[[ $(uname -s) == Darwin ]] || fail 'This launcher requires macOS Terminal.app'
for tool in osascript gh jq junie; do
    command -v "$tool" >/dev/null || fail "$tool is required"
done
junie=$(command -v junie)
[[ "$junie" == /* && -x "$junie" ]] || fail 'Junie must resolve to an absolute executable path'
help=$("$junie" --help) || fail 'Could not inspect Junie CLI help'
[[ "$help" == *--prompt* && "$help" == *--project* ]] || fail 'Installed Junie CLI lacks --prompt or --project; update it first'
gh auth status --hostname github.com || fail 'Authenticate GitHub CLI first'

# AppleScript quotes each argument for the Terminal login shell. No eval,
# credentials, forced trust, permission bypass, or headless execution.
for role in "${roles[@]}"; do
    osascript - "$script" "$role" "$junie" <<'APPLESCRIPT'
on run argv
    set cmd to "/bin/bash " & quoted form of (item 1 of argv) & " --worker " & quoted form of (item 2 of argv) & " " & quoted form of (item 3 of argv)
    tell application "Terminal"
        do script cmd
        activate
    end tell
end run
APPLESCRIPT
    printf 'Requested Terminal launch: %s\n' "$role"
    sleep 1
done
printf '\nLaunch requests sent. Check each window for Junie authentication, trust and command approvals.\n'
