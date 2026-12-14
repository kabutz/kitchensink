# SPDX-License-Identifier: AGPL-3.0-or-later
for role in planning core ui junie-qa finance logistics manufacturing operations integration; do
    dir="../kitchensink-$role"

    if [ ! -d "$dir" ]; then
        echo "Skipping $dir: does not exist"
        continue
    fi

    echo "========== Synchronizing $dir =========="

    if [ -n "$(git -C "$dir" status --porcelain)" ]; then
        echo "Skipping $dir: uncommitted changes"
        continue
    fi

    if ! git -C "$dir" merge --no-edit master; then
        echo "Merge failed in $dir. Resolve conflicts before continuing."
        break
    fi
done

git branch --list 'feature/*' \
    --format='%(refname:short)' |
while IFS= read -r branch; do
    printf '%-30s ' "$branch"
    git rev-list --left-right --count "master...$branch"
done
