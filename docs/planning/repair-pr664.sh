#!/usr/bin/env bash
# SPDX-License-Identifier: AGPL-3.0-or-later
# AI-generated educational example. Not production software.
#
# Repairs PR #664 ([KS-REC-047] / issue #401) so it can merge after master gained
# #662 (Receivables SUBSCRIPTION source, migration V11008) and #659 (V16008 test).
#
# For the Integration agent. Run from YOUR OWN checkout, with a clean tree, on the
# PR's issue branch (issue/401-ks-rec-047-...). It is history-preserving: it never
# rebases, force-pushes, resets or creates a merge commit. The result is ONE ordinary
# commit (single parent = the current PR head) whose tree equals PR + origin/master.
# A squash merge of the PR then diffs cleanly against master.
#
# Coordination: AGENTS.md requires owner coordination before updating an existing
# issue branch. Pass --owner-approved only after Heinz has agreed (or said so on #401).
#
#   scripts: prepare  -> merge origin/master (no commit), fix mechanical files,
#                        stop with a list of files needing human/agent judgment
#            finish   -> check for leftovers, run focused tests, create the single-parent
#                        commit, (optionally --push) push the same branch
#            abort    -> discard the uncommitted merge attempt (git merge --abort)
#
# Usage: docs/planning/repair-pr664.sh {prepare|finish|abort} --owner-approved [--push]

set -euo pipefail

EXPECTED_PR_HEAD=5865718f2be2752a14d85a4467853def4763879d   # PR #664 head when written
BRANCH_PREFIX=issue/401-
REPO=kabutz/kitchensink
RECV=erp-receivables/src/main/resources/META-INF/kitchensink/receivables/db/migration
SVC_TEST=erp-app/src/test/java/org/kitchensink/erp/app/ServiceFlywayRegistrationTest.java

cmd=${1:-}; shift || true
approved=no; push=no
for a in "$@"; do
    case $a in
        --owner-approved) approved=yes ;;
        --push) push=yes ;;
        *) echo "unknown argument: $a" >&2; exit 2 ;;
    esac
done
[[ $cmd =~ ^(prepare|finish|abort)$ ]] || { sed -n '2,30p' "$0"; exit 2; }
[[ $approved == yes || $cmd == abort ]] || { echo "Refusing: owner coordination required (--owner-approved)." >&2; exit 2; }

root=$(git rev-parse --show-toplevel); cd "$root"
branch=$(git branch --show-current)
[[ $branch == ${BRANCH_PREFIX}* ]] || { echo "Not on the #401 issue branch (on '$branch')." >&2; exit 1; }

if [[ $cmd == abort ]]; then git merge --abort; echo "Merge attempt discarded."; exit 0; fi

if [[ $cmd == prepare ]]; then
    [[ -z $(git status --porcelain) ]] || { echo "Working tree not clean." >&2; exit 1; }
    git fetch origin "refs/heads/master:refs/remotes/origin/master" "refs/heads/$branch:refs/remotes/origin/$branch"
    [[ $(git rev-parse HEAD) == "$(git rev-parse "origin/$branch")" ]] || { echo "Local branch differs from origin/$branch; reconcile first." >&2; exit 1; }
    if [[ $(git rev-parse HEAD) != $EXPECTED_PR_HEAD ]]; then
        echo "WARNING: PR head is $(git rev-parse --short HEAD), not ${EXPECTED_PR_HEAD:0:7}. Someone pushed; re-read PR #664 and review this script's assumptions."
        read -r -p "Continue? [y/N] " ok; [[ $ok == y ]] || exit 1
    fi
    echo "Merging origin/master $(git rev-parse --short origin/master) WITHOUT committing (conflicts expected)..."
    git merge --no-commit --no-ff origin/master || true

    # Mechanical fix 1: Service migration set. Master has 16001-16008; the PR adds 16009. Keep the PR's set (ours).
    # During "git merge origin/master" the PR branch is "ours" and master is "theirs".
    git checkout --ours -- "$SVC_TEST"
    grep -q '"16009"' "$SVC_TEST" || { echo "ServiceFlywayRegistrationTest lacks 16009 after resolution; stopping." >&2; exit 1; }
    git add "$SVC_TEST"

    # Mechanical fix 2: Receivables migration numbering. Master owns V11008 (SUBSCRIPTION).
    # The PR's V11008 (service source) and V11009 (tax-rule snapshot) move to V11009 / V11010.
    # They are unmerged, so renaming is allowed; master's applied V11008 stays immutable.
    if [[ -f $RECV/V11008__receivables_service_source.sql ]]; then
        git mv "$RECV/V11009__receivables_tax_rule_snapshot.sql" "$RECV/V11010__receivables_tax_rule_snapshot.sql"
        git mv "$RECV/V11008__receivables_service_source.sql"   "$RECV/V11009__receivables_service_source.sql"
    fi
    # The old V11008 rebuilt source_type from scratch and would drop master's SUBSCRIPTION support.
    # Replace it with an additive migration on top of master's V11008 constraints.
    { printf -- '-- SPDX-%s: AGPL-3.0-or-later\n' License-Identifier
  cat <<'SQL'
-- AI-generated educational example. Not production software.

ALTER TABLE receivables_invoice DROP CONSTRAINT receivables_invoice_source_ck;
ALTER TABLE receivables_invoice DROP CONSTRAINT receivables_invoice_source_type_ck;
ALTER TABLE receivables_invoice ADD CONSTRAINT receivables_invoice_source_type_ck CHECK (
    source_type IN ('SALES', 'MANUAL', 'SUBSCRIPTION', 'SERVICE')
);
ALTER TABLE receivables_invoice ADD CONSTRAINT receivables_invoice_source_ck CHECK (
    (source_type = 'SALES' AND sales_order_id IS NOT NULL)
    OR (source_type IN ('MANUAL', 'SUBSCRIPTION', 'SERVICE') AND sales_order_id IS NULL)
);
SQL
    } > "$RECV/V11009__receivables_service_source.sql"
    git add "$RECV"

    cat <<'MSG'

== Mechanical fixes applied ==
  * ServiceFlywayRegistrationTest: PR set 16001..16009
  * Receivables migrations: V11009__receivables_service_source.sql (new, additive, keeps SUBSCRIPTION)
    and V11010__receivables_tax_rule_snapshot.sql (renamed from V11009)

== Resolve BY HAND (semantic; keep BOTH sides' behavior) ==
  1. ReceivableInvoiceSourceType      : enum = SALES, MANUAL, SUBSCRIPTION, SERVICE (both javadocs)
  2. ReceivablesService               : keep createSubscriptionInvoice AND createServiceInvoice
  3. JdbcReceivablesService           : master's createCustomerInvoice(..., sourceType, proForma,
        exclusiveTaxRequired) replaces the PR's createManualOrProForma. Re-apply the PR's
        SERVICE additions onto createCustomerInvoice, then delete createManualOrProForma:
          - createServiceInvoice -> createCustomerInvoice(..., SERVICE, false, false) after authorizeWrite
          - service source-key normalisation (serviceSourceKey / serviceSourceKeyFromValue)
          - guard: pro forma only for MANUAL; SALES not creatable here
          - tax_rule_id line snapshot code the PR added in non-conflicting hunks (check it
            still compiles against master's refactored method/variables)
  4. erp-receivables/README.md        : migration list = V11007, V11008 (subscription),
        V11009 (service source), V11010 (tax-rule snapshot)
  5. erp-workflow/README.md already says V11008-V11010; change to V11009-V11010 and check
     docs/module-dependencies.md and erp-service/README.md for the same numbers.
Also check ReceivablesServiceTest compiles (auto-merged) and master's
ReceivablesSubscriptionMigrationUpgradeTest still passes (V11008 untouched).

When no conflict markers remain:  docs/planning/repair-pr664.sh finish --owner-approved [--push]
MSG
    git diff --name-only --diff-filter=U || true
    exit 0
fi

# ---- finish ----
[[ -f $(git rev-parse --git-path MERGE_HEAD) ]] || { echo "No merge in progress; run prepare first." >&2; exit 1; }
if git diff --name-only --diff-filter=U | grep -q .; then
    echo "Unresolved files:"; git diff --name-only --diff-filter=U; exit 1
fi
if git grep -nE '^(<<<<<<<|>>>>>>>) ' -- . >/dev/null; then
    echo "Conflict markers remain:"; git grep -nE '^(<<<<<<<|>>>>>>>) ' -- . | head; exit 1
fi
if ls "$RECV" | grep -q '^V11008__receivables_service_source'; then
    echo "Stale V11008 service migration still present." >&2; exit 1
fi
ls "$RECV" | grep -E 'V1100[89]|V11010'
git add -A

echo "== focused verification =="
./mvnw -B -pl erp-receivables,erp-service,erp-workflow -am test
./mvnw -B -pl erp-app -am test -Dtest=ServiceFlywayRegistrationTest -Dsurefire.failIfNoSpecifiedTests=false
./scripts/check-licenses.sh
git diff --cached --check

echo "== classify the unrelated Procurement CSRF failure =="
echo "PR #664 reported ProcurementCsrfFilterChainWebTest failing with unchanged Procurement files."
echo "Run it once on a clean origin/master checkout and record the result in the PR; it is not a #664 defect if it fails there too."

# Leave merge state, keep index/work tree, then make a normal SINGLE-PARENT commit.
git merge --quit
parent_before=$(git rev-parse HEAD)
git commit -q -m "[KS-REC-047] Reconcile with master: Receivables V11009/V11010 and SUBSCRIPTION source

Brings the tree up to origin/master $(git rev-parse --short origin/master) without a merge commit or history
rewrite. The Service source migration is now additive after master's V11008, the
tax-rule snapshot is V11010, and createServiceInvoice shares createCustomerInvoice.

Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>"
[[ $(git rev-list --parents -n1 HEAD | wc -w) -eq 2 && $(git rev-parse HEAD^) == "$parent_before" ]] || { echo "Commit is not single-parent!" >&2; exit 1; }
echo "Committed $(git rev-parse --short HEAD) (single parent $(git rev-parse --short HEAD^))."

if [[ $push == yes ]]; then
    git push origin "HEAD:refs/heads/$branch"      # fast-forward only; never --force
    gh pr comment 664 --repo "$REPO" --body "Compatibility repair pushed as an append-only commit $(git rev-parse --short HEAD) on top of $(git rev-parse --short HEAD^): synced to origin/master (#662/#659), Receivables migrations now V11009/V11010 (additive, keeps SUBSCRIPTION), tests/license checks as recorded in the commit. No force-push or merge commit."
else
    echo "Not pushed. Re-run 'git push origin HEAD:refs/heads/$branch' (fast-forward only) after review."
fi
git diff --stat origin/master...HEAD | tail -1
