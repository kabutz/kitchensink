#!/usr/bin/env bash
# SPDX-License-Identifier: AGPL-3.0-or-later
# KitchenSink ERP: serialize local issue assignment and print an agent prompt.
# Compatible with macOS Bash 3.2+. Requires git, gh (with api --slurp), jq.
# All dispatchers must share this Git common directory and use this script.
# This is not a distributed lock: do not assign issues concurrently elsewhere.
set -euo pipefail

REPO='kabutz/kitchensink'
export GH_HOST=github.com

usage() {
    cat <<'HELP'
Usage: ./scripts/assign-issue.sh ROLE ISSUE_NUMBER [--dry-run]
       ./scripts/assign-issue.sh ROLE ISSUE_NUMBER --resume [--dry-run]
       ./scripts/assign-issue.sh ROLE --next [--dry-run]
Roles: core ui qa finance logistics manufacturing operations integration
--next: choose highest priority (p0 first), then lowest issue number.
--dry-run: validate and print proposed assignment; do not change GitHub.
--resume: resume an actionable review correction on its existing branch; no new issue or branch is created.
Before --resume, verify requested changes remain outstanding on the exact PR head and no reviewer has an active claim on that PR; a pending review alone is not actionable.
Exit 3: no ready issue; exit 4: role already has work in progress.
Submitted issues in status:review do not block new independent work.
Run from any KitchenSink worktree. The owner and authorized role agents
may use this dispatcher. Use one live implementation session per role.
Independent clones need one owner-controlled/shared dispatcher; locks are local.
HELP
}

die() { printf 'ERROR: %s\n' "$*" >&2; exit 1; }
info() { printf '%s\n' "$*" >&2; }

if [[ ${1:-} == --help || ${1:-} == -h ]]; then usage; exit 0; fi
[[ $# -ge 2 && $# -le 4 ]] || { usage >&2; exit 2; }
role=$1
requested=$2
dry_run=false
resume=false
shift 2
while [[ $# -gt 0 ]]; do
    case "$1" in
        --dry-run) dry_run=true ;;
        --resume) resume=true ;;
        *) die "Unknown option: $1" ;;
    esac
    shift
done
case "$role" in
    core)          spec=01-core-commercial.md ;;
    ui)            spec=02-ui.md ;;
    qa)            spec=03-qa.md ;;
    junie-qa) die "Role junie-qa was renamed to qa; use ./scripts/assign-issue.sh qa. Complete the coordinated QA cutover before dispatch." ;;
    finance)       spec=04-finance.md ;;
    logistics)     spec=05-logistics.md ;;
    manufacturing) spec=06-manufacturing.md ;;
    operations)    spec=07-operations.md ;;
    integration)   spec=08-integration.md ;;
    *) die "Unknown role: $role" ;;
esac
[[ $requested == --next || $requested =~ ^[1-9][0-9]*$ ]] || die 'Supply a positive issue number or --next.'
if $resume && [[ $requested == --next ]]; then
    die '--resume requires a specific issue number.'
fi
for cmd in git gh jq; do command -v "$cmd" >/dev/null || die "Missing command: $cmd"; done
common_dir=$(git rev-parse --path-format=absolute --git-common-dir) || die 'Run inside a KitchenSink Git worktree.'
actual_repo=$(gh repo view --json nameWithOwner --jq '.nameWithOwner') || die 'Cannot determine repository; check gh auth status.'
[[ $actual_repo == "$REPO" ]] || die "Expected $REPO, found $actual_repo."

# mkdir is atomic on the local filesystem. All linked worktrees share this path.
# Never remove somebody else's lock, including one left after a crash.
lock="$common_dir/kitchensink-issue-dispatch.lock"
if ! mkdir "$lock" 2>/dev/null; then
    die "Dispatcher lock unavailable: $lock. Retry later. Remove an empty stale lock only after confirming no dispatcher is running."
fi
trap 'rmdir "$lock" 2>/dev/null || true' EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

api() { gh api --hostname github.com "$@"; }
# Fail closed during the post-merge label cutover; never start a second QA queue.
if [[ $role == qa ]]; then
    ownership_labels=$(api --paginate --slurp "repos/$REPO/labels?per_page=100" | jq -ce 'add // []')
    if jq -e 'any(.[]; .name == "agent:junie-qa")' <<< "$ownership_labels" >/dev/null; then
        die "QA ownership cutover required: pause old claimers/publishers and rename agent:junie-qa to agent:qa in place before dispatch."
    fi
fi
# Use the REST listing rather than search indexing; paginate every page.
role_issues=$(api --method GET --paginate --slurp "repos/$REPO/issues" \
    -f state=open -f "labels=agent:$role" -f per_page=100 | jq -ce 'add // []')
active=$(jq -r '.[] | select(.pull_request == null) |
    select(any(.labels[]; .name == "status:in-progress")) |
    "#\(.number) \(.title)"' <<< "$role_issues")
if [[ -n $active ]]; then
    info "Role $role already has open work in progress:"
    info "$active"
    info "Recover the existing local/remote issue branch from assignment comments and PR heads; do not create a duplicate or claim another issue."
    exit 4
fi
# Existing reviews do not occupy the active implementation slot. List them so
# the agent can check for review corrections and overlapping pending work.
reviews=$(jq -r '.[] | select(.pull_request == null) |
    select(any(.labels[]; .name == "status:review")) |
    "#\(.number) \(.title)"' <<< "$role_issues")
if [[ -n $reviews ]]; then
    info "Role $role has pending reviews (non-blocking):"
    info "$reviews"
fi

if [[ $requested == --next ]]; then
    # A missing priority sorts last. Explicit assignment can override tie order.
    number=$(jq -r '[.[] | select(.pull_request == null) |
        select(([.labels[].name | select(startswith("agent:"))]) == ["agent:'"$role"'"]) |
        select(([.labels[].name | select(startswith("status:"))]) == ["status:ready"]) |
        select(all(.labels[]; .name != "type:epic" and .name != "type:feature")) |
        select((.assignees // []) | length == 0) |
        . + {rank: ([.labels[].name | select(test("^priority:p[0-3]$")) | .[-1:] | tonumber] | min // 4)}] |
        sort_by(.rank, .number) | .[0].number // empty' <<< "$role_issues")
    if [[ -z $number ]]; then
        info "No ready issue for $role. Remain on clean home branch feature/$role after parking and running the verified origin/master synchronization script (AGENTS.md section 13)."
        exit 3
    fi
else
    number=$requested
fi

endpoint="repos/$REPO/issues/$number"
issue=$(api "$endpoint")
# Validate the actual current issue, not just the previously retrieved list.
# --resume is an author-confirmed correction request: the caller must first
# verify the exact PR head and actionable reviewer feedback, not merely a
# pending review status.
expected_status=status:ready
if $resume; then expected_status=status:review; fi
jq -e --arg owner "agent:$role" --arg status "$expected_status" '
    .state == "open" and .pull_request == null and (.locked != true) and
    ([.labels[].name | select(startswith("agent:"))] == [$owner]) and
    ([.labels[].name | select(startswith("status:"))] == [$status]) and
    all(.labels[]; .name != "type:epic" and .name != "type:feature") and
    ((.assignees // []) | length == 0)
' <<< "$issue" >/dev/null || {
    if $resume; then
        die "#$number is not an open, unlocked, unassigned review leaf owned solely by $role."
    fi
    die "#$number is not an open, unlocked, unassigned ready leaf owned solely by $role."
}

children=$(api --paginate --slurp "$endpoint/sub_issues?per_page=100" | jq -ce 'add // []')
[[ $(jq 'length' <<< "$children") -eq 0 ]] || die "#$number is a parent/tracking issue."
blocked=$(api --paginate --slurp "$endpoint/dependencies/blocked_by?per_page=100" | jq -ce 'add // []')
unresolved=$(jq -r '.[] | select(.state != "closed" or .state_reason != "completed") | "#\(.number) \(.title)"' <<< "$blocked")
if [[ -n $unresolved ]]; then
    info "$unresolved"
    if $resume; then
        die "#$number has unresolved native dependencies; no claim was made. Use --next for unrelated ready work."
    fi
    die "#$number has unresolved native GitHub dependencies; do not claim it. Use --next for unrelated ready work."
fi
# Closed dependencies are necessary, not proof of integration. The planner owns
# that semantic check; the implementing agent must verify the actual master.
if $resume; then
    [[ -z $(git status --porcelain) ]] || die 'The current worktree is dirty; preserve/checkpoint it before resuming.'
    current_root=$(cd -P -- "$(git rev-parse --show-toplevel)" && pwd)
    current_branch=$(git branch --show-current)
    local_branches=$(git for-each-ref --format='%(refname:short)' "refs/heads/issue/$number-*") || die 'Cannot inspect local issue branches.'
    remote_refs=$(git ls-remote --heads origin "refs/heads/issue/$number-*") || die 'Cannot inspect remote issue branches.'
    remote_branches=$(awk '{sub("^refs/heads/", "", $2); print $2}' <<< "$remote_refs")
    branches=$(printf '%s\n%s\n' "$local_branches" "$remote_branches" | sed '/^$/d' | sort -u)
    branch_count=$(awk 'NF { count++ } END { print count + 0 }' <<< "$branches")
    [[ $branch_count -eq 1 ]] || die "#$number has $branch_count recoverable issue branches; resolve branch ambiguity before resuming. No issue or branch was created."
    branch=$branches
    local_sha=$(git rev-parse --verify "refs/heads/$branch^{commit}" 2>/dev/null || true)
    remote_sha=$(awk -v ref="refs/heads/$branch" '$2 == ref { print $1 }' <<< "$remote_refs")
    if [[ -n $local_sha && -n $remote_sha && $local_sha != "$remote_sha" ]]; then
        die "$branch has divergent local and remote tips; preserve both and reconcile before resuming. No claim was made."
    fi
    case "$current_branch" in
        "feature/$role"|"$branch") ;;
        *) die "Current checkout is on $current_branch, not feature/$role or $branch; preserve it before resuming." ;;
    esac
    worktrees=$(git worktree list --porcelain) || die 'Cannot inspect Git worktrees.'
    worktree_path=''
    while IFS= read -r line; do
        case "$line" in
            'worktree '*) worktree_path=${line#worktree } ;;
            "branch refs/heads/$branch")
                [[ $worktree_path == "$current_root" ]] || die "$branch is checked out in another worktree ($worktree_path). No claim was made."
                ;;
        esac
    done <<< "$worktrees"
else
    slug=$(jq -r '.title | ascii_downcase | gsub("[^a-z0-9]+"; "-") | .[0:65] | sub("^-+"; "") | sub("-+$"; "")' <<< "$issue")
    [[ -n $slug ]] || slug=task
    branch="issue/$number-$slug"
fi
title=$(jq -r '.title' <<< "$issue")
url=$(jq -r '.html_url' <<< "$issue")

print_prompt() {
    if $resume; then
        resume_instructions="Resume the actionable review correction on existing branch $branch. Use --resume only after confirming exact-head reviewer feedback still requests changes and no reviewer has an active claim on that PR; a pending review by itself is not actionable. Do not create another issue or branch. Fetch origin, verify the branch commit/PR and reviewer feedback, and recover this branch only if it is not checked out in another worktree. If the branch or feedback is ambiguous, stop and preserve the issue without creating a replacement. No Planning or owner authorization is required for this safe correction."
    else
        resume_instructions="Start from verified origin/master on branch $branch ONLY if no implementation branch for this issue exists. For an incomplete active/resumed issue, inspect assignment comments, PR heads and local/remote issue/$number-* refs (fetch origin first). Recover that existing branch, even if its title/slug changed. Do not create a duplicate, overwrite or reset existing work. Home feature/$role is a parking branch, never an implementation base; new issues branch from origin/master."
    fi
    cat <<PROMPT
Read AGENTS.md, specs/agents/00-shared-contract.md and specs/agents/$spec.

You are explicitly assigned GitHub issue #$number in $REPO ($url), role $role.
Read the complete issue and comments: gh issue view $number --repo $REPO --comments.
Confirm the assigned worktree, preserve prior work, and verify that it is clean.
Fetch origin and verify all prerequisites are integrated into master. Check open
PRs (including your own) for dependencies, overlapping files and review requests.
If this issue relies on or materially conflicts with pending work, report it as
blocked; do not claim this issue, and use --next for unrelated ready work.
$resume_instructions
Implement ONLY this issue and its acceptance criteria, including tests and
Javadoc/documentation where applicable. Respect module ownership and the
1,000 production LOC planning ceiling; report consequential blockers or scope
changes. A full reactor run is appropriate for significant shared-infrastructure
changes or when the assigned work requires it.
Run the smallest focused tests or module verification that covers the change,
and record the actual command, outcome and any unrun checks. Do not run clean
or the full reactor routinely; Integration and CI own full-reactor verification.
Commit and push only your issue branch. Submit a concise PR against master with
the issue reference, summary, acceptance evidence, tests actually run/results,
and outstanding checks or limitations. Use Closes #$number only for a PR that
resolves the issue; otherwise use a non-closing reference.
Keep known-failing QA reproductions separate until their associated fix is ready.
For a review-only assignment, report independent review evidence instead of
creating an unnecessary PR. For blocked work, record exact evidence and use
--next for unrelated ready work; do not invent or bypass a missing dependency.
After appropriate targeted verification and a verified PR submission, link it
and transition status:in-progress to status:review. Preserve its branch and
confirm your worktree is clean. Return to permanent home feature/$role, then run
./scripts/sync-worktrees.sh --current to fetch origin/master and fast-forward
where possible. First verify the local script matches the fetched origin/master
blob; if not, use the external temporary-file procedure in AGENTS.md section 13.
Never run a legacy home script to update itself. Read current instructions from
origin/master if the home cannot fast-forward. If the home is absent, fetch first and create it from
origin/master; preserve any existing ahead/divergent home without resetting.
Before requesting another independent issue, inspect actionable corrections on
your own review issues. Resume an eligible correction with --resume on its same
branch before using --next; no Planning or owner authorization is required. Do
not wait for full CI, review or merge. Prior PRs may remain under review. Never
base a new issue on an unmerged PR. One active implementation issue per role.
A blocked correction does not occupy the slot; use --next for unrelated ready
work. If no eligible correction or ready work exists, remain on the home branch
with a clean working tree and stop. Stop and reconcile uncertain status.
Synchronization skips dirty worktrees, active issue branches, divergent/ahead
homes and planning. Never create merge commits, force-push or hard-reset.
Independent Docker clones must coordinate claims through one owner-controlled
or shared dispatcher checkout; clone-local locks do not serialize containers.
Never push, approve or merge your own work into master.
PROMPT
}

info "Role: $role | Issue #$number: $title"
if $resume; then
    info "Resuming review correction on existing branch: $branch"
else
    info "New-issue branch suggestion (recover any existing branch first): $branch"
fi
if $dry_run; then
    info 'DRY RUN: no GitHub changes made; do not start implementation from this preview.'
    print_prompt
    exit 0
fi

# One PATCH replaces the status while preserving the other current labels.
# The shared local lock serializes cooperating callers; GitHub does not provide
# a compare-and-swap on this update. Do not concurrently edit dispatch labels.
payload=$(jq -c --arg previous "$expected_status" '{labels: ([.labels[].name | select(. != $previous)] + ["status:in-progress"])}' <<< "$issue")
if ! result=$(printf '%s\n' "$payload" | api --method PATCH "$endpoint" --input -); then
    die "Status update failed or outcome is uncertain; inspect #$number before retrying."
fi
jq -e --arg owner "agent:$role" '
    .state == "open" and
    ([.labels[].name | select(startswith("agent:"))] == [$owner]) and
    ([.labels[].name | select(startswith("status:"))] == ["status:in-progress"])
' <<< "$result" >/dev/null || die "Unexpected state after assignment; inspect #$number manually."
if $resume; then
    assignment_comment="Review correction resumed by the $role agent through the KitchenSink dispatcher. Recover existing branch \`$branch\`; no issue or branch was created."
else
    assignment_comment="Assigned to the $role agent by the KitchenSink dispatcher. New-issue branch suggestion: \`$branch\`; recover any existing implementation branch first."
fi
if ! api --method POST "$endpoint/comments" -f "body=$assignment_comment" >/dev/null; then
    die "#$number is already marked in-progress. Assignment comment failed; add it manually and resume this issue rather than assigning another."
fi
info "Assigned #$number to $role. Follow the generated prompt (or pass it to the agent):"
print_prompt
