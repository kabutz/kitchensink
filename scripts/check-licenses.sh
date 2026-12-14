#!/bin/sh
# SPDX-License-Identifier: AGPL-3.0-or-later
# AI-generated educational example. Not production software.
set -eu
exec python3 "$(dirname "$0")/check_licenses.py" "$@"
