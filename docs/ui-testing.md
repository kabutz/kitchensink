# UI testing and verification

AI-generated educational example. Not production software.

## Automated checks

`UiWebTest` requests `/dashboard`, `/ui-gallery` and a representative feature
page (`/crm/accounts`) through the embedded HTTP server. It checks rendered
content, unavailable dashboard data, educational fixture labeling, shared
feature-page brand/navigation and local CSS/SVG asset responses. All 112
standalone page templates are checked for the local theme resources and shared
header/skip-target contract. Existing platform and feature MVC/acceptance tests
continue to exercise their routes and server-side authorization.

The repository gate is:

```sh
./mvnw clean verify
```

On the current feature-page styling revision, the gate passed under Amazon
Corretto 25.0.4.1 with 205 Surefire and 12 Failsafe tests; failures, errors and
skips were all zero.

This verifies the current Maven build, existing tests and named-module
distribution checks. For a live local run after verification:

```sh
SPRING_PROFILES_ACTIVE=ui ./scripts/run.sh
```

The UI profile listens at `http://127.0.0.1:8081` and stores H2 data in
`./data/kitchensink-ui`.

## Manual checks

The supplied reference PNGs are design references, not captured application
screenshots. Browser-based visual, keyboard, zoom, print and offline acceptance
has not been performed for this update. The available Chrome DevTools CLI cannot
start with the installed Node.js 18.17.0 runtime because its `/v` regular
expression flag is unsupported. For manual review, check the dashboard and
representative feature pages at 360, 768, 1024, 1440 and 1920 CSS-pixel
viewports,
keyboard-only navigation, 200% zoom, shell offcanvas focus return, browser print
and operation with external network access disabled.
