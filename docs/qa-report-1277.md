<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# QA report — issue #1277

AI-generated educational QA record. Not production software.

## Scope and baseline

This browser re-check covers the Fulfillment filter fix from merged PR #1276
and the workforce utilization report from merged PR #1262. The packaged
named-module UI was built and run at exact integrated source SHA
`84bab032ccff4790421b5a55e0ebdebff38209e5`, Java `25.0.5.1`, using remote
Chromium `160.0.8195.19`. The isolated H2 database used the `SMALL` fictional
demo profile with `DEMO-MFG` and the local `ADMIN` teaching persona. No
application source was changed.

## Browser results

The focused Playwright check measured document and body scroll widths at the
five requested CSS-pixel widths and at 720px/DPR 2 (a 200%-zoom-equivalent
viewport). The report and print view returned HTTP 200.

| Route | 360 | 768 | 1024 | 1440 | 1920 | 720 / DPR 2 |
| --- | --- | --- | --- | --- | --- | --- |
| `/fulfillment` | Pass | Pass | Pass | Pass | Pass | Pass |
| `/reporting/workforce-utilization` | Pass | Pass | Pass | Pass | Pass | Pass |
| `/reporting/workforce-utilization/print` | Pass | Pass | **Fail** | Pass | Pass | Pass |

At 1024 × 900 in screen media, the workforce print page measured
`document.documentElement.scrollWidth=1154`,
`document.body.scrollWidth=1154`, and `clientWidth=1024`; its detail table was
1110px wide. Under print media at the same viewport, the document and body
measured 1110px against the 1024px viewport. This is tracked as
[issue #1282](https://github.com/kabutz/kitchensink/issues/1282). No other
tested viewport overflowed.

The workforce report rendered 10 employee detail rows, and its print view
rendered the same 10 rows. The SMALL `DEMO-MFG` fixture has fewer than the
50-row page size, so there was no next-page link and pagination beyond the
current employee-detail page could not be exercised. The print button invoked
`window.print()` and its navigation controls were hidden under print media.

Keyboard traversal reached all 143 visible tab stops across the three routes
at 360px and 1440px: Fulfillment 44/44 and 55/55, report 14/14 and 26/26, and
print view 2/2 at both widths. All three routes fit at the 720px/DPR-2
200%-equivalent viewport.

## Commands and outcomes

- `./mvnw -B -pl erp-app -am verify` — failed before packaging the app: 26
  reactor modules succeeded, but two `erp-demo-data` tests failed the same
  receipt reconciliation assertion (`expected 0, got -1`):
  `DemoDataSeedSafetyTinyTest.failedCompletionAuditIsNotCompleteAndRetryFinishesWithoutDuplicates`
  and `PurchaseHistoryBehaviorTest.tinyProfileCreatesItsDeclaredPurchaseOrderCount`.
- `./mvnw -B -pl erp-app -am -Dtest=UiWebTest -Dsurefire.failIfNoSpecifiedTests=false verify`
  — passed all 28 reactor modules; 14 `UiWebTest` tests and the packaged
  `ModuleResourceCollisionIT` passed with zero failures/errors/skips.
- `PYTHONDONTWRITEBYTECODE=1 KITCHENSINK_TESTED_SHA=84bab032 /usr/local/bin/playwright-python erp-app/src/test/scripts/req0001_66_browser_recheck.py`
  — one browser test failed only on the confirmed print-view overflow in
  issue #1282; remaining width, keyboard, detail-row, print-button and zoom
  checks passed. The script is an intentional known-failing reproduction and
  is not suitable for integration until #1282 is fixed.
- `./scripts/check-licenses.sh` — passed; 2,161 files inspected, 0 errors.

## Change size

- Production code/configuration: 0 lines added or deleted.
- Test code: +236 / -0 lines.
- Documentation: +68 / -0 lines.