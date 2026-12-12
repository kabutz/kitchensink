# UI testing and verification

AI-generated educational example. Not production software.

## Automated checks

`UiWebTest` requests `/dashboard`, `/ui-gallery`, a representative standalone
feature page (`/crm/accounts`) and the newly integrated full-shell routes
(`/storefront`, `/assets`, `/workforce` and `/projects`) through the embedded
HTTP server. It checks rendered content, dashboard availability states,
educational fixture labeling, navigation entries, local CSS/SVG assets and
current-page shell rendering. All 112 earlier standalone page templates are
checked for the local theme resources and shared header/skip-target contract.
Existing platform and feature MVC/acceptance tests continue to exercise their
routes and server-side authorization.

The repository gate is:

```sh
./mvnw clean verify
```

On the `feature/ui` worktree based at integration point `5f75c44`,
`JAVA_HOME=<Amazon Corretto 25.0.4.1> ./mvnw -B clean verify` passed with 301
Surefire and 13 Failsafe tests; failures, errors and skips were all zero.

This verifies the current Maven build, existing tests and named-module
distribution checks. For a live local run after verification:

```sh
SPRING_PROFILES_ACTIVE=ui ./scripts/run.sh
```

The UI profile listens at `http://127.0.0.1:8081` and stores H2 data in
`./data/kitchensink-ui`.

## Manual checks

The supplied reference PNGs are design references, not captured application
screenshots. Actual screenshots of the packaged application are saved in
`docs/screenshots/`: dashboard at 360, 768, 1024, 1440 and 1920 CSS-pixel
viewports, and CRM accounts at 1440. These were captured with headless Chrome
158.0.8127.108 against the Java 25 UI profile. Chrome DevTools viewport
emulation confirmed no horizontal overflow at those widths; the 360px document
and body widths were both 360px.

The CRM accounts route and its shared brand header rendered at HTTP 200.
Bootstrap CSS/JS, theme and print CSS, compact logo and SVG sprite all returned
HTTP 200 from local resources. Keyboard smoke checks confirmed Tab focuses the
skip link and then the mobile navigation control with a visible focus outline;
opening the mobile navigation and pressing Escape closes it and restores focus
to its toggle.

The pre-existing `data/kitchensink-ui.mv.db` could not start because Flyway
validation detected unapplied resolved migration `05002`. It was preserved; the
visual run used a separate fresh database inside the worktree and removed that
temporary database afterward.

Still pending: Enter/Space activation of controls, full keyboard/focus review,
200% zoom, form validation/retained-value workflows, representative print
documents, and offline/no-JavaScript checks. The saved screenshots are visual
evidence, not a substitute for these interaction checks.
