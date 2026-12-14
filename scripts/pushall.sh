# SPDX-License-Identifier: AGPL-3.0-or-later
git branch --list 'feature/*' \
    --format='%(refname:short)' |
while IFS= read -r branch; do
    echo "========== Pushing $branch =========="
    git push -u origin "$branch:$branch" || break
done
