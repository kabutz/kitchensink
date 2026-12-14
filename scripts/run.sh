#!/bin/sh
# SPDX-License-Identifier: AGPL-3.0-or-later
# AI-generated educational example. Not production software.
set -eu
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
cd "$DATA_ROOT"
mkdir -p data
exec java --add-modules ALL-MODULE-PATH --module-path "$ROOT/lib" \
  --module org.kitchensink.erp.app/org.kitchensink.erp.app.KitchenSinkApplication "$@"
