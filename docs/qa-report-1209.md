<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# QA report — issue #1209

AI-generated educational QA record. Not production software.

## Scope and baseline

This report covers REQ-0001 step 7, acceptance criteria 1, 4, 5 and 6. The
automated tests ran on `issue/1209-ks-req0001-64-independently-verify-dashboard-metrics-visual-refe`
at tested source SHA `d450e31c6976373c33ba422d5e80bb41501df9fd`, the verified
`origin/master` when the issue branch was created. No production code was
changed.

## Verification results

- **Metric availability and real zero (criterion 4):**
  `DashboardMetricEvidenceWebTest` verifies that Revenue YTD is absent and
  named under “Not yet reported” without a fiscal-year source, then renders
  `EUR 0.00` after an empty fiscal year is supplied.
- **Chart totals and linked details (criterion 5):** The same deterministic
  test seeds three inventory categories (€40, €60, €90) and one €119 overdue
  receivable. It compares exact chart-table row sums to source aggregates,
  follows the Inventory Value and Aging Receivables links, and verifies the
  displayed detail rows/buckets reconcile to those totals. Dashboard and
  detail GETs do not add audit events.
- **Composited chart contrast (criterion 6):**
  `python3 -B erp-app/src/test/scripts/test_dashboard_chart_contrast.py` passed
  all 3 tests. The checks resolve the seven chart tones, calculate WCAG
  relative-luminance ratios against both dark panel-gradient endpoints,
  composite the 16%-opacity neutral bar track over both surfaces, and verify
  chart text, links and focus colors meet their 4.5:1 or 3:1 thresholds.
- **Focused regression suite:**
  `./mvnw -B -pl erp-app -am -Dtest=DashboardMetricEvidenceWebTest,DashboardMetricsWebTest,ChartPresentationTest -Dsurefire.failIfNoSpecifiedTests=false test`
  passed across all 28 reactor modules; 19 tests ran with zero failures,
  errors or skips.
- **1440px reference comparison (criterion 1): OPEN.** No Chromium, Chrome,
  Firefox or `/usr/local/bin/playwright-python` executable is available;
  browser environment variables are unset and the documented browser hosts do
  not resolve. Existing screenshots in `docs/screenshots/` describe earlier
  revisions and are not presented as current evidence. No fresh screenshot or
  visual comparison was performed.

No behavioral or contrast defect was confirmed by the automated checks. The
1440px visual criterion remains open for a browser-equipped QA run; the known
dashboard overflow remains with its separately tracked issue.