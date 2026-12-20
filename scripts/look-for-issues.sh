#!/usr/bin/env bash
# SPDX-License-Identifier: AGPL-3.0-or-later
gh api --paginate --slurp 'repos/kabutz/kitchensink/issues?state=open&per_page=100' | jq -r '
    [.[][] | select(has("pull_request") | not)] as $issues |
    ["AGENT", "READY", "ACTIVE", "BLOCKED", "REVIEW", "TOTAL"],
    (
        ["core", "ui", "qa", "finance", "logistics", "manufacturing",
         "operations", "integration"][] as $agent |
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
