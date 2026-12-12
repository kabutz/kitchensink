git branch --list 'feature/*' \
    --format='%(refname:short)' |
while IFS= read -r branch; do
    echo "========== Pushing $branch =========="
    git push -u origin "$branch:$branch" || break
done
