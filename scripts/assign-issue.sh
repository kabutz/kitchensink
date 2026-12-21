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
       ./scripts/assign-issue.sh ROLE ISSUE_NUMBER --resume [--fresh --evidence TEXT] [--dry-run]
       ./scripts/assign-issue.sh ROLE ISSUE_NUMBER --complete --evidence TEXT [--dry-run]
       ./scripts/assign-issue.sh ROLE --next [--dry-run]
Roles: core ui qa finance logistics manufacturing operations integration
--next: choose highest priority (p0 first), then lowest issue number.
--dry-run: validate and print proposed assignment; do not change GitHub.
--resume: resume an actionable correction on its existing branch, or recover/create a safe correction branch from linked PR history.
--fresh: after a closed, unmerged PR head is unavailable, acknowledge the missing commit SHA and create from origin/master; requires --evidence.
--complete: close a review issue only after confirming its acceptance criteria are satisfied in origin/master; requires --evidence.
Before --resume, verify exact-head requested changes remain outstanding and no reviewer is actively working the PR; a pending review alone is not actionable.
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
[[ $# -ge 2 && $# -le 8 ]] || { usage >&2; exit 2; }
role=$1
requested=$2
dry_run=false
resume=false
complete=false
fresh=false
evidence=''
shift 2
while [[ $# -gt 0 ]]; do
    case "$1" in
        --dry-run) dry_run=true ;;
        --resume) resume=true ;;
        --complete) complete=true ;;
        --fresh) fresh=true ;;
        --evidence)
            [[ $# -ge 2 && -n $2 ]] || die '--evidence requires a non-empty explanation.'
            evidence=$2
            shift
            ;;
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
if $complete && { [[ $requested == --next ]] || $resume || $fresh; }; then
    die '--complete requires one specific issue and cannot be combined with --resume or --fresh.'
fi
if $fresh && ! $resume; then die '--fresh is only valid with --resume.'; fi
if $complete || $fresh; then
    [[ -n $evidence ]] || die '--complete and --fresh require --evidence TEXT.'
elif [[ -n $evidence ]]; then
    die '--evidence is only valid with --complete or --fresh.'
fi
for cmd in git gh jq; do command -v "$cmd" >/dev/null || die "Missing command: $cmd"; done
common_dir=$(git rev-parse --path-format=absolute --git-common-dir) || die 'Run inside a KitchenSink Git worktree.'
repository=$(gh api --hostname github.com "repos/$REPO") || die 'Cannot determine repository; check gh auth status.'
actual_repo=$(jq -r '.full_name // empty' <<< "$repository")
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
    candidates=$(jq -r '[.[] | select(.pull_request == null) |
        select(([.labels[].name | select(startswith("agent:"))]) == ["agent:'"$role"'"]) |
        select(([.labels[].name | select(startswith("status:"))]) == ["status:ready"]) |
        select(all(.labels[]; .name != "type:epic" and .name != "type:feature")) |
        select((.assignees // []) | length == 0) |
        . + {rank: ([.labels[].name | select(test("^priority:p[0-3]$")) | .[-1:] | tonumber] | min // 4)}] |
        sort_by(.rank, .number) | .[].number' <<< "$role_issues") || die 'Cannot rank ready issues.'
    number=''
    while IFS= read -r next_candidate; do
        [[ -n $next_candidate ]] || continue
        candidate_endpoint="repos/$REPO/issues/$next_candidate"
        candidate_children=$(api --paginate --slurp "$candidate_endpoint/sub_issues?per_page=100" | jq -ce 'add // []') || \
            die "Cannot inspect sub-issues for #$next_candidate."
        if [[ $(jq 'length' <<< "$candidate_children") -gt 0 ]]; then
            info "Skipping #$next_candidate: parent/tracking issue."
            continue
        fi
        candidate_blocked=$(api --paginate --slurp "$candidate_endpoint/dependencies/blocked_by?per_page=100" | jq -ce 'add // []') || \
            die "Cannot inspect native dependencies for #$next_candidate."
        candidate_unresolved=$(jq -r '.[] | select(.state != "closed" or .state_reason != "completed") | "#\(.number) \(.title)"' <<< "$candidate_blocked")
        if [[ -n $candidate_unresolved ]]; then
            info "Skipping #$next_candidate: unresolved native GitHub dependencies."
            info "$candidate_unresolved"
            continue
        fi
        number=$next_candidate
        break
    done <<< "$candidates"
    if [[ -z $number ]]; then
        info "No eligible ready issue for $role. Remain on clean home branch feature/$role after parking and running the verified origin/master synchronization script (AGENTS.md section 13)."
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
if $resume || $complete; then expected_status=status:review; fi
jq -e --arg owner "agent:$role" --arg status "$expected_status" '
    .state == "open" and .pull_request == null and (.locked != true) and
    ([.labels[].name | select(startswith("agent:"))] == [$owner]) and
    ([.labels[].name | select(startswith("status:"))] == [$status]) and
    all(.labels[]; .name != "type:epic" and .name != "type:feature") and
    ((.assignees // []) | length == 0)
' <<< "$issue" >/dev/null || {
    if $resume || $complete; then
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
    if $resume || $complete; then
        die "#$number has unresolved native dependencies; no claim was made. Use --next for unrelated ready work."
    fi
    die "#$number has unresolved native GitHub dependencies; do not claim it. Use --next for unrelated ready work."
fi
# Closed dependencies are necessary, not proof of integration. The agent must
# verify the actual origin/master capabilities and exact outstanding feedback.
branch=''
branch_action=''
pr_number=''
pr_head_sha=''
pr_head_ref=''
history_note=''
created_branch_locally=false
local_branches=''
remote_refs=''
remote_branches=''
branches=''
pr_records='[]'
if $resume || $complete; then
    [[ -z $(git status --porcelain) ]] || die 'The current worktree is dirty; preserve/checkpoint it before resuming.'
    current_root=$(cd -P -- "$(git rev-parse --show-toplevel)" && pwd)
    current_branch=$(git branch --show-current)
    timeline=$(api --paginate --slurp "$endpoint/timeline?per_page=100") || die "Cannot inspect linked PR history for #$number."
    linked_pr_numbers=$(jq -r 'add // [] | .[] | select(.event == "cross-referenced") | .source.issue? | select(.pull_request != null) | .number' <<< "$timeline" | sort -un)
    while IFS= read -r linked_pr; do
        [[ -n $linked_pr ]] || continue
        linked_pr_data=$(api "repos/$REPO/pulls/$linked_pr") || die "Cannot inspect linked PR #$linked_pr."
        if jq -e --arg prefix "issue/$number-" '
            .base.ref == "master" and ((.head.ref // "") | startswith($prefix))
        ' <<< "$linked_pr_data" >/dev/null; then
            pr_records=$(jq --argjson pr "$linked_pr_data" '. + [$pr]' <<< "$pr_records")
        fi
    done <<< "$linked_pr_numbers"
    open_prs=$(api --paginate --slurp "repos/$REPO/pulls?state=open&per_page=100" | jq -ce 'add // []') || die 'Cannot inspect open pull requests for duplicate claims.'
    while IFS= read -r linked_pr_data; do
        [[ -n $linked_pr_data ]] || continue
        if jq -e --arg prefix "issue/$number-" '
            .base.ref == "master" and ((.head.ref // "") | startswith($prefix))
        ' <<< "$linked_pr_data" >/dev/null; then
            linked_pr=$(jq -r '.number' <<< "$linked_pr_data")
            if ! jq -e --argjson number "$linked_pr" 'any(.[]; .number == $number)' <<< "$pr_records" >/dev/null; then
                pr_records=$(jq --argjson pr "$linked_pr_data" '. + [$pr]' <<< "$pr_records")
            fi
        fi
    done <<< "$(jq -c '.[]' <<< "$open_prs")"

    local_branches=$(git for-each-ref --format='%(refname:short)' "refs/heads/issue/$number-*") || die 'Cannot inspect local issue branches.'
    remote_refs=$(git ls-remote --heads origin "refs/heads/issue/$number-*") || die 'Cannot inspect remote issue branches.'
    remote_branches=$(awk '{sub("^refs/heads/", "", $2); print $2}' <<< "$remote_refs")
    branches=$(printf '%s\n%s\n' "$local_branches" "$remote_branches" | sed '/^$/d' | sort -u)
    branch_count=$(awk 'NF { count++ } END { print count + 0 }' <<< "$branches")
fi

fetch_master() {
    git fetch origin refs/heads/master:refs/remotes/origin/master >/dev/null || die 'Could not fetch origin/master; no assignment or branch was created.'
    git rev-parse --verify 'refs/remotes/origin/master^{commit}' || die 'origin/master is unavailable.'
}

check_checkout_for_branch() {
    local candidate=$1 worktrees worktree_path line
    case "$current_branch" in
        "feature/$role"|"$candidate") ;;
        *) die "Current checkout is on $current_branch, not feature/$role or $candidate; preserve it before resuming." ;;
    esac
    worktrees=$(git worktree list --porcelain) || die 'Cannot inspect Git worktrees.'
    worktree_path=''
    while IFS= read -r line; do
        case "$line" in
            'worktree '*) worktree_path=${line#worktree } ;;
            "branch refs/heads/$candidate")
                [[ $worktree_path == "$current_root" ]] || die "$candidate is checked out in another worktree ($worktree_path). No claim was made."
                ;;
        esac
    done <<< "$worktrees"
}

check_branch_tips() {
    local candidate=$1 local_sha remote_sha
    local_sha=$(git rev-parse --verify "refs/heads/$candidate^{commit}" 2>/dev/null || true)
    remote_sha=$(awk -v ref="refs/heads/$candidate" '$2 == ref { print $1 }' <<< "$remote_refs")
    if [[ -n $local_sha && -n $remote_sha && $local_sha != "$remote_sha" ]]; then
        die "$candidate has divergent local and remote tips; preserve both and reconcile before resuming. No claim was made."
    fi
    printf '%s|%s' "$local_sha" "$remote_sha"
}

verify_claim_state() {
    local current_role_issues current_active current_children current_blocked current_unresolved
    local latest_local_branches latest_remote_refs latest_remote_branches expected_local_branches
    local latest_open_prs issue_open_prs issue_open_count
    current_role_issues=$(api --method GET --paginate --slurp "repos/$REPO/issues" \
        -f state=open -f "labels=agent:$role" -f per_page=100 | jq -ce 'add // []') || die 'Cannot recheck the role assignment slot.'
    current_active=$(jq -r '.[] | select(.pull_request == null) |
        select(any(.labels[]; .name == "status:in-progress")) |
        "#\(.number) \(.title)"' <<< "$current_role_issues")
    [[ -z $current_active ]] || die "Role $role acquired conflicting active work before assignment: $current_active. No issue status was changed."
    issue=$(api "$endpoint") || die "Cannot re-read #$number before assignment."
    jq -e --arg owner "agent:$role" --arg status "$expected_status" '
        .state == "open" and .pull_request == null and (.locked != true) and
        ([.labels[].name | select(startswith("agent:"))] == [$owner]) and
        ([.labels[].name | select(startswith("status:"))] == [$status]) and
        all(.labels[]; .name != "type:epic" and .name != "type:feature") and
        ((.assignees // []) | length == 0)
    ' <<< "$issue" >/dev/null || die "#$number changed ownership or status before assignment; no status was changed."
    current_children=$(api --paginate --slurp "$endpoint/sub_issues?per_page=100" | jq -ce 'add // []') || die 'Cannot recheck issue parent status.'
    [[ $(jq 'length' <<< "$current_children") -eq 0 ]] || die "#$number became a parent issue; no status was changed."
    current_blocked=$(api --paginate --slurp "$endpoint/dependencies/blocked_by?per_page=100" | jq -ce 'add // []') || die 'Cannot recheck prerequisite dependencies.'
    current_unresolved=$(jq -r '.[] | select(.state != "closed" or .state_reason != "completed") | "#\(.number) \(.title)"' <<< "$current_blocked")
    [[ -z $current_unresolved ]] || die "Prerequisites changed before assignment: $current_unresolved. No status was changed."

    if ! $resume && ! $complete; then
        return 0
    fi

    latest_local_branches=$(git for-each-ref --format='%(refname:short)' "refs/heads/issue/$number-*" | sed '/^$/d' | sort -u) || die 'Cannot recheck local issue branches.'
    if $created_branch_locally; then
        expected_local_branches=$(printf '%s\n' "$latest_local_branches" | awk -v branch="$branch" '$0 != branch' | sed '/^$/d' | sort -u)
    else
        expected_local_branches=$latest_local_branches
    fi
    [[ $expected_local_branches == "$(printf '%s\n' "$local_branches" | sed '/^$/d' | sort -u)" ]] || \
        die "Local issue branches for #$number changed during dispatch; preserve and inspect them before retrying."
    latest_remote_refs=$(git ls-remote --heads origin "refs/heads/issue/$number-*") || die 'Cannot recheck remote issue branches.'
    latest_remote_branches=$(awk '{sub("^refs/heads/", "", $2); print $2}' <<< "$latest_remote_refs" | sed '/^$/d' | sort -u)
    [[ $latest_remote_branches == "$(printf '%s\n' "$remote_branches" | sed '/^$/d' | sort -u)" ]] || \
        die "Remote issue branches for #$number changed during dispatch; preserve and inspect them before retrying."

    latest_open_prs=$(api --paginate --slurp "repos/$REPO/pulls?state=open&per_page=100" | jq -ce 'add // []') || die 'Cannot recheck open PR conflicts.'
    issue_open_prs=$(jq -c --arg prefix "issue/$number-" '[.[] | select(.base.ref == "master" and ((.head.ref // "") | startswith($prefix)))]' <<< "$latest_open_prs")
    issue_open_count=$(jq 'length' <<< "$issue_open_prs")
    if $complete; then
        [[ $issue_open_count -eq 0 ]] || die "An implementation PR opened for #$number during completion; leave the issue open and reconcile the PR."
    elif [[ $branch_action == existing_open_pr || $branch_action == rehydrate_open_pr ]]; then
        [[ $issue_open_count -eq 1 && $(jq -r '.[0].number' <<< "$issue_open_prs") == "$pr_number" ]] || \
            die "Open PR state for #$number changed during recovery; no issue status was changed."
    else
        [[ $issue_open_count -eq 0 ]] || die "A competing open PR appeared for #$number; no issue status was changed."
    fi
}

create_branch_from_master() {
    local candidate=$1
    if $dry_run; then
        return
    fi
    master_sha=$(fetch_master) || exit 1
    git switch -c "$candidate" "$master_sha" || die "Could not create $candidate from origin/master; existing work was not overwritten."
    created_branch_locally=true
    current_branch=$candidate
    current_root=$(cd -P -- "$(git rev-parse --show-toplevel)" && pwd)
}

if $complete; then
    [[ $branch_count -eq 0 ]] || die "#$number still has $branch_count local/remote issue branches; preserve and inspect them instead of closing the issue."
    case "$current_branch" in
        "feature/$role"|"issue/$number-"*) ;;
        *) die "Current checkout is on $current_branch; use feature/$role or a branch for #$number before completing the issue." ;;
    esac
    open_pr_count=$(jq '[.[] | select(.state == "open")]|length' <<< "$pr_records")
    [[ $open_pr_count -eq 0 ]] || die "#$number still has an open implementation PR; reconcile that PR before completing the issue."
    if $dry_run; then
        master_sha=$(git rev-parse --verify 'refs/remotes/origin/master^{commit}' 2>/dev/null) || die 'origin/master is unavailable; fetch it before completion.'
        info "DRY RUN: would close #$number as completed after verifying acceptance at origin/master $master_sha. Evidence: $evidence"
        exit 0
    fi
    verify_claim_state
    master_sha=$(fetch_master) || exit 1
    completion_comment="Review correction completed: the assigned agent verified the issue acceptance criteria against integrated origin/master at $master_sha. Evidence: $evidence"
    api --method POST "$endpoint/comments" -f "body=$completion_comment" >/dev/null || die 'Could not record completion evidence; issue was not closed.'
    close_payload=$(jq -cn --arg master "$master_sha" --argjson labels "$(jq '[.labels[].name | select(. != "status:review")]' <<< "$issue")" \
        '{state:"closed",state_reason:"completed",labels:$labels}')
    close_result=$(printf '%s\n' "$close_payload" | api --method PATCH "$endpoint" --input -) || die 'Completion update failed or is uncertain; inspect the issue before retrying.'
    jq -e '.state == "closed" and .state_reason == "completed"' <<< "$close_result" >/dev/null || die 'Issue completion state did not verify; inspect it manually.'
    info "Completed #$number against origin/master $master_sha; no implementation branch was created."
    exit 0
fi

if $resume; then
    open_pr_count=$(jq '[.[] | select(.state == "open")]|length' <<< "$pr_records")
    [[ $open_pr_count -le 1 ]] || die "#$number has multiple open PRs; resolve the duplicate/conflicting PR claims before resuming."
    if [[ $open_pr_count -eq 1 ]]; then
        linked_pr=$(jq -c '[.[] | select(.state == "open")][0]' <<< "$pr_records")
        pr_number=$(jq -r '.number' <<< "$linked_pr")
        pr_head_ref=$(jq -r '.head.ref' <<< "$linked_pr")
        pr_head_sha=$(jq -r '.head.sha' <<< "$linked_pr")
        branch=$pr_head_ref
        tips=$(check_branch_tips "$branch")
        local_sha=${tips%%|*}
        remote_sha=${tips#*|}
        if [[ -z $local_sha && -z $remote_sha ]]; then
            branch_action=rehydrate_open_pr
        else
            [[ -z $remote_sha || $remote_sha == "$pr_head_sha" ]] || die "Open PR #$pr_number head differs from its remote branch; preserve and reconcile before resuming."
            [[ -z $local_sha || $local_sha == "$pr_head_sha" ]] || die "Open PR #$pr_number head differs from its local branch; preserve and reconcile before resuming."
            branch_action=existing_open_pr
        fi
    elif [[ $(jq 'length' <<< "$pr_records") -gt 0 ]]; then
        linked_pr=$(jq -c '[.[]] | sort_by(.number) | last' <<< "$pr_records")
        pr_number=$(jq -r '.number' <<< "$linked_pr")
        pr_head_ref=$(jq -r '.head.ref' <<< "$linked_pr")
        pr_head_sha=$(jq -r '.head.sha' <<< "$linked_pr")
        if [[ -n $(jq -r 'select(.merged_at != null) | .number // empty' <<< "$linked_pr") ]]; then
            branch="issue/$number-correction-pr-$pr_number"
            known_branches=$(jq -r '.[].head.ref' <<< "$pr_records")
            while IFS= read -r candidate; do
                [[ -n $candidate ]] || continue
                if [[ $candidate != "$branch" ]] && ! jq -e --arg ref "$candidate" 'any(.[]; .head.ref == $ref)' <<< "$pr_records" >/dev/null; then
                    die "Unlinked issue branch $candidate may contain unpublished work; preserve it before creating a correction branch."
                fi
            done <<< "$branches"
            target_tips=$(check_branch_tips "$branch")
            target_local=${target_tips%%|*}
            target_remote=${target_tips#*|}
            if [[ -n $target_local || -n $target_remote ]]; then
                branch_action=existing_correction
            else
                branch_action=merged_correction
            fi
        else
            known_branches=$(jq -r '.[].head.ref' <<< "$pr_records")
            while IFS= read -r candidate; do
                [[ -n $candidate ]] || continue
                if [[ $candidate != "$pr_head_ref" ]] && ! jq -e --arg ref "$candidate" 'any(.[]; .head.ref == $ref)' <<< "$pr_records" >/dev/null; then
                    die "Unlinked issue branch $candidate may contain unpublished work; preserve it before recovering PR #$pr_number."
                fi
            done <<< "$branches"
            if printf '%s\n' "$branches" | awk -v ref="$pr_head_ref" '$0 == ref { found=1 } END { exit !found }'; then
                branch=$pr_head_ref
                branch_action=existing_closed_pr
                tips=$(check_branch_tips "$branch")
                local_sha=${tips%%|*}
                remote_sha=${tips#*|}
                if ! git cat-file -e "$pr_head_sha^{commit}" 2>/dev/null; then
                    die "PR #$pr_number head $pr_head_sha is not available locally; fetch and reconcile its existing branch without replacing it."
                fi
                branch_sha=${local_sha:-$remote_sha}
                if [[ $branch_sha != "$pr_head_sha" ]]; then
                    [[ -n $local_sha ]] && git merge-base --is-ancestor "$pr_head_sha" "$local_sha" || \
                        die "$branch does not contain closed PR #$pr_number head $pr_head_sha; preserve both histories."
                fi
            else
                branch="issue/$number-recovery-pr-$pr_number"
                target_tips=$(check_branch_tips "$branch")
                target_local=${target_tips%%|*}
                target_remote=${target_tips#*|}
                if [[ -n $target_local || -n $target_remote ]]; then
                    branch_action=existing_recovery
                else
                    branch_action=recover_closed_pr
                fi
            fi
        fi
    else
        branch_count=$(awk 'NF { count++ } END { print count + 0 }' <<< "$branches")
        [[ $branch_count -eq 1 ]] || die "#$number has $branch_count recoverable issue branches and no linked implementation PR; resolve the branch/history ambiguity before resuming. Use --next for unrelated ready work."
        branch=$branches
        branch_action=existing_branch
        check_branch_tips "$branch" >/dev/null
    fi

    if $fresh && [[ $branch_action != recover_closed_pr && $branch_action != existing_fresh_closed_pr ]]; then
        die '--fresh is only allowed after a closed, unmerged PR head cannot be recovered.'
    fi
    if ! $dry_run; then verify_claim_state; fi
    if [[ $branch_action == merged_correction || $branch_action == fresh_closed_pr ]]; then
        create_branch_from_master "$branch"
    elif [[ $branch_action == rehydrate_open_pr || $branch_action == recover_closed_pr ]]; then
        if ! $dry_run; then
            if git cat-file -e "$pr_head_sha^{commit}" 2>/dev/null; then
                recovery_sha=$pr_head_sha
            else
                fetch_output=$(git fetch origin "refs/pull/$pr_number/head" 2>&1) || fetch_code=$?
                if [[ ${fetch_code:-0} -ne 0 ]]; then
                    if [[ $fetch_output == *"couldn't find remote ref"* || $fetch_output == *"not our ref"* ]]; then
                        if [[ $branch_action == recover_closed_pr ]] && $fresh; then
                            branch="issue/$number-fresh-pr-$pr_number"
                            branch_action=fresh_closed_pr
                            fresh_tips=$(check_branch_tips "$branch")
                            fresh_local=${fresh_tips%%|*}
                            fresh_remote=${fresh_tips#*|}
                            if [[ -z $fresh_local && -z $fresh_remote ]]; then
                                create_branch_from_master "$branch"
                            else
                                branch_action=existing_fresh_closed_pr
                            fi
                            history_note="Closed unmerged PR #$pr_number head $pr_head_sha could not be fetched; its PR remains the preserved history record. The outstanding correction scope was confirmed by the author: $evidence. The new branch is $branch and must be based on current origin/master."
                        else
                            die "Closed/open PR #$pr_number head $pr_head_sha is unavailable. Preserve the PR history; for a closed-unmerged PR with established outstanding scope, retry with --resume --fresh --evidence TEXT. If acceptance is already satisfied in master, use --complete --evidence TEXT."
                        fi
                    else
                        die "Could not recover PR #$pr_number head (fetch failed for a reason other than a missing ref); preserve all history and retry after resolving access/network state."
                    fi
                else
                    recovery_sha=$(git rev-parse --verify 'FETCH_HEAD^{commit}') || die "Fetched PR #$pr_number head is not a commit."
                fi
            fi
            if [[ $branch_action == rehydrate_open_pr || $branch_action == recover_closed_pr ]]; then
                [[ $recovery_sha == "$pr_head_sha" ]] || die "Fetched PR #$pr_number head $recovery_sha differs from recorded head $pr_head_sha; preserve both histories."
                git switch -c "$branch" "$recovery_sha" || die "Could not recover PR #$pr_number into $branch without overwriting existing work."
                created_branch_locally=true
                current_branch=$branch
            fi
        fi
    elif [[ $branch_action == existing_fresh_closed_pr ]]; then
        $fresh || die "Fresh correction branch $branch already exists; rerun --resume --fresh --evidence TEXT to recover the documented scope."
        history_note="Closed unmerged PR #$pr_number head $pr_head_sha could not be fetched; its PR remains the preserved history record. The outstanding correction scope was confirmed by the author: $evidence. Existing branch $branch is preserved."
    fi
    check_checkout_for_branch "$branch"
    if [[ -n $history_note ]] && ! $dry_run; then
        verify_claim_state
        api --method POST "$endpoint/comments" -f "body=$history_note" >/dev/null || die 'Could not document the unavailable prior commits; no issue status was changed.'
    fi
else
    slug=$(jq -r '.title | ascii_downcase | gsub("[^a-z0-9]+"; "-") | .[0:65] | sub("^-+"; "") | sub("-+$"; "")' <<< "$issue")
    [[ -n $slug ]] || slug=task
    branch="issue/$number-$slug"
fi
title=$(jq -r '.title' <<< "$issue")
url=$(jq -r '.html_url' <<< "$issue")

print_prompt() {
    if $resume; then
        case "$branch_action" in
            existing_open_pr|rehydrate_open_pr)
                resume_instructions="Resume the exact open PR #$pr_number on branch $branch; update that PR rather than creating another. Verify the exact-head review request and that no reviewer is actively working it."
                ;;
            merged_correction|existing_correction)
                resume_instructions="Implement only the outstanding correction on $branch, based on the latest origin/master, and reference merged PR #$pr_number. Preserve the merged branch and PR; create/update one correction PR, never amend or duplicate the merged PR."
                ;;
            existing_closed_pr|recover_closed_pr)
                resume_instructions="Recover the closed, unmerged PR #$pr_number history on branch $branch. Preserve the old PR and its commits; continue the established correction scope and open at most one PR."
                ;;
            fresh_closed_pr|existing_fresh_closed_pr)
                resume_instructions="Continue the explicitly scoped correction on $branch, based on latest origin/master. The unavailable closed PR #$pr_number head $pr_head_sha and the author-provided evidence are documented on the issue; preserve the closed PR as history and create at most one new PR."
                ;;
            *)
                resume_instructions="Resume the actionable review correction on existing branch $branch. Verify exact-head feedback remains outstanding and no reviewer has an active claim. Do not create another issue or branch."
                ;;
        esac
        resume_instructions+=" No Planning or owner authorization is required for an eligible safe correction. If evidence is insufficient or recovery is blocked, do not claim this correction; use --next for unrelated ready work."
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
your own review issues. Resume an eligible correction with --resume before
using --next; no Planning or owner authorization is required. The dispatcher
reuses an open-PR branch, creates a correction branch from latest origin/master
for merged work, and recovers closed-unmerged PR heads before any evidenced
fresh fallback. Use --complete only when acceptance is already satisfied in
master and no implementation branch/open PR remains. Do not wait for full CI,
review or merge. Prior PRs may remain under review. Never base a new issue on an
unmerged PR. One active implementation issue per role. A blocked correction
does not occupy the slot; use --next for unrelated ready work. If no eligible
correction or ready work exists, remain on the home branch with a clean working
tree and stop. Stop and reconcile uncertain status.
Synchronization skips dirty worktrees, active issue branches, divergent/ahead
homes and planning. Never create merge commits, force-push or hard-reset.
Independent Docker clones must coordinate claims through one owner-controlled
or shared dispatcher checkout; clone-local locks do not serialize containers.
Never push, approve or merge your own work into master.
PROMPT
}

info "Role: $role | Issue #$number: $title"
if $resume; then
    case "$branch_action" in
        existing_open_pr|rehydrate_open_pr) info "Resuming existing PR #$pr_number on branch: $branch" ;;
        merged_correction|existing_correction) info "Correction for merged PR #$pr_number uses branch: $branch" ;;
        existing_closed_pr|recover_closed_pr) info "Recovering closed PR #$pr_number on branch: $branch" ;;
        fresh_closed_pr|existing_fresh_closed_pr) info "Fresh correction for unrecoverable PR #$pr_number uses branch: $branch; missing commits are documented." ;;
        *) info "Resuming review correction on existing branch: $branch" ;;
    esac
else
    info "New-issue branch suggestion (recover any existing branch first): $branch"
fi
if $dry_run; then
    info 'DRY RUN: no GitHub changes made; do not start implementation from this preview.'
    print_prompt
    exit 0
fi

verify_claim_state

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
    case "$branch_action" in
        existing_open_pr|rehydrate_open_pr)
            assignment_comment="Review correction resumed by the $role agent through the KitchenSink dispatcher on branch \`$branch\` for existing PR #$pr_number. Update that PR; do not create a duplicate."
            ;;
        merged_correction|existing_correction)
            assignment_comment="Review correction for #$number resumed by the $role agent on branch \`$branch\`, based on origin/master, referencing merged PR #$pr_number. The merged PR and its branch history are preserved."
            ;;
        existing_closed_pr|recover_closed_pr)
            assignment_comment="Review correction for #$number resumed on branch \`$branch\`, recovering closed unmerged PR #$pr_number head $pr_head_sha. Preserve the closed PR history; do not create duplicate open PRs."
            ;;
        fresh_closed_pr|existing_fresh_closed_pr)
            assignment_comment="Review correction for #$number resumed on branch \`$branch\`, based on origin/master after the unavailable head of closed unmerged PR #$pr_number ($pr_head_sha) and the confirmed outstanding scope were documented. Preserve the closed PR history; do not create duplicate open PRs."
            ;;
        *)
            assignment_comment="Review correction resumed by the $role agent through the KitchenSink dispatcher on existing branch \`$branch\`. No issue or duplicate branch was created."
            ;;
    esac
else
    assignment_comment="Assigned to the $role agent by the KitchenSink dispatcher. New-issue branch suggestion: \`$branch\`; recover any existing implementation branch first."
fi
if ! api --method POST "$endpoint/comments" -f "body=$assignment_comment" >/dev/null; then
    die "#$number is already marked in-progress. Assignment comment failed; add it manually and resume this issue rather than assigning another."
fi
info "Assigned #$number to $role. Follow the generated prompt (or pass it to the agent):"
print_prompt
