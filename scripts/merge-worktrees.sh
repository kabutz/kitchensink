#!/usr/bin/env bash
# SPDX-License-Identifier: AGPL-3.0-or-later
# Merge checked-out KitchenSink feature branches into master.
# Compatible with macOS Bash 3.2 and newer. Run with all agents paused.
set -euo pipefail

cd "$(git rev-parse --show-toplevel)"

if [[ "$(git symbolic-ref --quiet --short HEAD || true)" != master ]]; then
    echo 'ERROR: Run this from the master worktree.' >&2
    exit 1
fi

require_clean() {
    if [[ -n "$(git status --porcelain)" ]] ||
       git rev-parse --quiet --verify MERGE_HEAD >/dev/null; then
        echo 'ERROR: Master worktree is dirty or a merge is in progress.' >&2
        exit 1
    fi
}

require_clean
# Update the common baseline without creating an unexpected merge commit.
git pull --ff-only origin master

# Discover actual worktrees, not stale local feature branches.
feature_branches=$(git worktree list --porcelain |
    awk '/^branch refs\/heads\/feature\// {sub(/^branch refs\/heads\//, ""); print}' |
    LC_ALL=C sort -u)

is_worktree_branch() {
    printf '%s\n' "$feature_branches" | grep -Fxq -- "$1"
}

merge_branch() {
    local branch=$1
    if git merge-base --is-ancestor "$branch" HEAD; then
        printf 'Already integrated: %s\n' "$branch"
        return 0
    fi

    require_clean
    printf '\n========== Merging %s ==========\n' "$branch"
    # Verify the combined tree before creating the merge commit.
    if ! git merge --no-ff --no-commit "$branch"; then
        echo "Merge failed: $branch. Resolve conflicts and verify, or run git merge --abort." >&2
        exit 1
    fi

    if ! ./mvnw clean verify; then
        echo "Build failed: $branch. No merge commit was created." >&2
        echo 'Investigate the pending merge or abandon it with git merge --abort.' >&2
        exit 1
    fi

    # Do not silently include changes produced by a build outside the merge.
    if ! git diff --quiet || [[ -n "$(git ls-files --others --exclude-standard)" ]]; then
        echo 'ERROR: Build left unstaged or untracked files. Review before committing.' >&2
        exit 1
    fi

    git commit --no-edit
    printf 'Integrated and verified: %s\n' "$branch"
}

# Preferred dependency order; actual readiness still needs human review.
ordered=(feature/planning feature/core feature/ui feature/logistics feature/finance feature/operations
         feature/manufacturing feature/integration)
for branch in "${ordered[@]}"; do
    if is_worktree_branch "$branch"; then
        merge_branch "$branch"
    fi
done

# Include additional feature worktrees, leaving independent QA until last.
while IFS= read -r branch; do
    case "$branch" in
        ''|feature/planning|feature/core|feature/ui|feature/logistics|feature/finance|feature/operations|feature/manufacturing|feature/integration|feature/junie-qa) continue ;;
    esac
    merge_branch "$branch"
done <<< "$feature_branches"

if is_worktree_branch feature/junie-qa; then
    merge_branch feature/junie-qa
fi

printf '\nAll feature worktree branches integrated into master.\n'
git status --short --branch
printf '\nReview the result, then publish with: git push origin master\n'
