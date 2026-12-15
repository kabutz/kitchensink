#!/usr/bin/env bash
# SPDX-License-Identifier: AGPL-3.0-or-later
gh issue list --repo kabutz/kitchensink     --state open     --limit 1000     --json number,labels | jq -r '
    . as $issues |
    ["AGENT", "READY", "ACTIVE", "BLOCKED", "REVIEW", "TOTAL"],
    (
        ["core", "finance", "logistics", "manufacturing",
         "operations", "integration", "junie-qa", "ui"][] as $agent |
        [$issues[] |
            select(any(.labels[]; .name == ("agent:" + $agent)))
        ] as $owned |
        [
            $agent,
            ($owned | map(select(any(.labels[];
                .name == "status:ready"))) | length),
            ($owned | map(select(any(.labels[];
                .name == "status:in-progress"))) | length),
            ($owned | map(select(any(.labels[];
                .name == "status:blocked"))) | length),
            ($owned | map(select(any(.labels[];
                .name == "status:review"))) | length),
            ($owned | length)
        ]
    ) | @tsv
' | column -t
