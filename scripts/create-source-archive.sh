#!/bin/sh
# SPDX-License-Identifier: AGPL-3.0-or-later
# AI-generated educational example. Not production software.
set -eu

if [ "$#" -ne 2 ]; then
  echo "Usage: $0 <commit> <output.tar.gz>" >&2
  exit 2
fi

root=$(git -C "$(dirname "$0")/.." rev-parse --show-toplevel)
commit=$(git -C "$root" rev-parse --verify "$1^{commit}")
output=$2
if [ -e "$output" ]; then
  echo "Refusing to overwrite: $output" >&2
  exit 1
fi
case "$output" in
  /*) ;;
  *) output="$(pwd -P)/$output" ;;
esac
git -C "$root" archive --format=tar.gz --prefix=kitchensink-erp/ \
  --output="$output" "$commit" -- . \
  ':(exclude).idea' ':(exclude)docs/planning/__pycache__'
printf 'Created %s from commit %s\n' "$output" "$commit"
