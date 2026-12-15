#!/usr/bin/env bash
# SPDX-License-Identifier: AGPL-3.0-or-later
# Compatibility entry point; all synchronization policy lives in sync-worktrees.sh.
set -euo pipefail
script_dir=$(cd -P -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
exec "$script_dir/sync-worktrees.sh" "$@"
