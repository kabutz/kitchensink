#!/bin/sh
# SPDX-License-Identifier: AGPL-3.0-or-later
# AI-generated educational example. Not production software.
set -eu
if [ "${1:-}" != "--confirm" ] || [ "$#" -ne 1 ]; then
  echo "Usage: $0 --confirm (deletes only the distribution's demo database files)" >&2
  exit 2
fi
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd -P)
DATA_ROOT="$ROOT"
if [ ! -d "$ROOT/lib" ]; then
  ROOT="$ROOT/erp-app/target/distribution"
elif [ -f "$ROOT/../../../pom.xml" ] && [ -f "$ROOT/../../../erp-app/pom.xml" ]; then
  DATA_ROOT=$(CDPATH= cd -- "$ROOT/../../.." && pwd -P)
fi
if [ ! -d "$ROOT/lib" ]; then
  echo "Distribution not found; run ./mvnw clean verify first." >&2
  exit 1
fi
DATA="$DATA_ROOT/data"
if [ -L "$DATA" ]; then
  echo "Refusing symbolic-link data directory." >&2
  exit 1
fi
if [ ! -d "$DATA" ]; then
  echo "No demo data directory."
  exit 0
fi
for file in "$DATA/kitchensink.mv.db" "$DATA/kitchensink.trace.db"; do
  if [ -L "$file" ]; then
    echo "Refusing symbolic-link database file: $file" >&2
    exit 1
  fi
done
rm -f -- "$DATA/kitchensink.mv.db" "$DATA/kitchensink.trace.db"
echo "Demo database reset."
