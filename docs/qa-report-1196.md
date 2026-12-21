<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# QA report — issue #1196

AI-generated educational QA record. Not production software.

## Scope and baseline

This report covers REQ-0001 step 7, acceptance criteria 2, 3, 7, 8 and 9. The
tests were run on issue branch `issue/1196-ks-req0001-62-independently-verify-shell-coverage-context-switch`
at source SHA `36a27e546e469f2544cf1075f821608cb1602a3b`, the verified
`origin/master` at assignment. PR #1227, which changes the CRM accounts table,
merged later as `64cffa1`; current `origin/master` is
`0941fb562dab1d2d0c97ca5aee99fb28723e7443`. This report does not claim that
the tests below ran against those later commits.

## Verification results

- **Shell coverage and active navigation (criterion 2):** The existing
  `ModuleNavigationContributorRouteTest` passed in the full app verification.
  These existing tests were reused rather than duplicated.
- **Entity/persona context switching and isolation (criterion 3):**
  `./mvnw -B -pl erp-app -am -Dtest=ShellContextSwitchingAcrossModulePagesTest -Dsurefire.failIfNoSpecifiedTests=false test`
  passed. The new test visits each available module landing page, checks both
  shell selectors, switches to a second entity as admin, then switches to
  Viewer after explicitly revoking that entity's membership. The selected
  entity falls back to the default and the restricted CRM sentinel is absent.
- **Existing behavior (criterion 9):** `./mvnw -B -pl erp-app -am verify`
  passed across all 28 reactor modules: 167 app tests and the packaged
  `ModuleResourceCollisionIT` completed with zero failures, errors or skips.
- **Packaged resources (criterion 8):**
  `python3 erp-app/src/test/scripts/packaged_ui_smoke.py --port 8082` passed on
  the packaged named-module application. It verified 17 same-origin assets
  (including both Inter fonts, Bootstrap, shared styles/scripts, WebP images,
  SVG marks and the icon sprite), expected media types, and no external asset
  URLs in the scanned dashboard/CRM pages. The harness rejects external asset
  URLs before requesting them; no host network settings were changed.
- **Responsive widths, keyboard and 200% zoom (criterion 7): OPEN.** No
  Chromium/Chrome/Firefox executable or Python Playwright installation is
  available in this environment. No viewport, keyboard, or zoom checks were
  run for this baseline; existing screenshots and browser notes in
  `docs/ui-testing.md` refer to earlier revisions and are not substituted for
  current evidence.

No new behavioral defect was confirmed during the automated checks. The
responsive criterion remains open for a browser-equipped verification against
the current integrated source.