# UI agent handoff

AI-generated educational example. Not production software.

## Shared presentation contract

**AVAILABLE** in the existing UI docs and `erp-platform` resources:

- Layout: `platform/layout :: page(title, activeNav, actor, currentPersona, selectedEntity, entities, personaChoices, unreadCount, content)`.
- Standalone-page chrome: `platform/fragments/module-header :: moduleHeader`, providing the compact brand, working global links and keyboard skip link without requiring shell context.
- Components: `platform/fragments/components.html` exposes `pageHeader(title, subtitle, eyebrow)`, `alerts(error, message)`, `statusBadge(label, tone)`, `metricCard(title, value, description, tone)` and `emptyState(title, message, actionUrl, actionLabel)`.
- Standalone-page styles: `/kitchensink/css/ks-module-pages.css`; the earlier 112 standalone page templates load it after the shared theme and component styles. Newly integrated Assets, Projects, Workforce and Storefront pages compose the full platform shell.
- Resource paths: `/kitchensink/css/ks-theme.css`, `/kitchensink/css/ks-shell.css`, `/kitchensink/css/ks-components.css`, `/kitchensink/css/ks-print.css`, `/kitchensink/js/shell.js`, `/kitchensink/icons/sprite.svg` and `/kitchensink/img/kitchensink-{mark,icon,monochrome,duck}.svg`.
- Rendering conventions: use server-rendered values and `th:text` for record content; provide `activeNav` explicitly; use only implemented routes; keep example data labeled; do not make reporting values in the browser.
- Details and examples: `docs/ui-design-system.md`, `docs/ui-navigation.md` and `docs/ui-testing.md`.

No platform Java navigation or asset-serving change is requested. No domain API,
dependency, migration or root registration change is proposed. The shared
sidebar and dashboard now expose the confirmed entry routes for newly integrated
modules. Dashboard reporting/task metrics remain dependent on contracts from
Integration and the owning modules; the implemented Storefront is linked as a
destination without embedding unverified metrics.

## Checkpoint

- Earlier verified UI shell fix: `acae8ceac8b921b4fc9e000bab4990b00a607634`.
- Standalone-page styling and fragment adoption were committed as `3a033f2`; this checkpoint starts from integration point `5f75c44`.
- Navigation reconciliation and UI test updates are committed as `570b44d4102544b93309c8e068c0d544b75e0c38`.
- At `e2e61e2c767c3eff38a5ba16db882eb73a5b423c`, Java 25 targeted UI tests passed (5/5); with `JAVA_HOME` set to Amazon Corretto 25.0.4.1, `./mvnw -B clean verify` passed 312 Surefire and 13 Failsafe tests with no failures, errors or skips. Aggregate JaCoCo coverage was 95.68% line and 79.20% branch.
- Responsive screenshots are captured in `docs/screenshots/`. Browser follow-up found one 360px overflow in Accounting’s “Account mappings” table (`scrollWidth=426`, viewport `360`). The Accounting owner should wrap it with `.table-responsive` and retest; UI has not edited the Accounting-owned template.
- Dashboard, CRM accounts, Sales, Inventory, Accounting and Storefront passed the 720 CSS-pixel / device-scale-factor-2 no-overflow check. A current sweep at 360, 768, 1024, 1440 and 1920 CSS pixels found only the documented 360px Accounting overflow. Mobile/desktop keyboard toggles, no-JavaScript project search rendering and Storefront print-media styling were also checked.
- Packaged route smoke and local Bootstrap/CSS/JS/SVG asset requests succeeded at `127.0.0.1:8081`; Persona Search and Audit correctly returned 403 for the Viewer. A current 390x844 browser check confirmed Enter opens the mobile navigation and Escape closes it with focus restored.
- No invoice or quotation rows existed in the isolated acceptance database, so actual document-print and POST error-retention behavior remain pending. The inspected Storefront page referenced no external resources; an actual offline run was not performed.
- Worktree: `/Users/heinz/git/kitchensink-ui`, branch `feature/ui`.
- Test/build evidence and browser-check limitation: `docs/agents/ui/status.md`.
- The standalone styling changes do not alter domain logic, module routes,
  authorization or feature forms. The older standalone controllers do not
  publish the full entity/persona shell context; newly integrated
  Assets/Projects/Workforce/Storefront views already compose that shell.
- Dashboard reporting values remain blocked on published contracts. The
  existing UI-profile H2 database also needs Core/Integration triage: Flyway
  validation reports unapplied resolved migration `05002`. It was preserved;
  browser checks used a separate fresh database. See `docs/ui-testing.md` and
  `docs/agents/ui/status.md` for exact verification and remaining acceptance.
- Review order: the navigation reconciliation is UI-only and can be reviewed
  after the shared presentation changes; it requires no Core registration or
  domain API follow-up.
- The Accounting responsive issue is an owner handoff, not permission for UI to
  modify the Accounting template. Request the owner change through the
  integration handoff process, then repeat the 360px browser check.
