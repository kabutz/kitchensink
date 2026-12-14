# SPDX-License-Identifier: AGPL-3.0-or-later
git branch --list 'feature/*' \
    --format='%(refname:short)' |
while IFS= read -r branch; do
    if git merge-base --is-ancestor "$branch" master; then
        printf '\nUpdating %s\n' "$branch"
        git fetch . "refs/heads/master:refs/heads/$branch"
    else
        printf '\nPreserving %s (contains unique commits)\n' "$branch"
    fi
done
