# UI testing and verification

AI-generated educational example. Not production software.

## Automated checks

`UiWebTest` requests `/dashboard` and `/ui-gallery` through the embedded HTTP
server. It checks server-rendered page content, explicitly unavailable dashboard
data, educational fixture labeling and local CSS/SVG asset responses. Existing
platform and feature MVC/acceptance tests continue to exercise their routes and
server-side authorization.

The repository gate is:

```sh
./mvnw clean verify
```

This verifies the current Maven build, existing tests and named-module
distribution checks. For a live local run after verification:

```sh
SPRING_PROFILES_ACTIVE=ui ./scripts/run.sh
```

The UI profile listens at `http://127.0.0.1:8081` and stores H2 data in
`./data/kitchensink-ui`.

## Manual checks

The supplied reference PNGs are design references, not captured application
screenshots. No claim is made here that browser-based visual, keyboard, zoom,
print or offline acceptance has been performed. For manual review, check the
dashboard and gallery at 360, 768, 1024, 1440 and 1920 CSS pixels, keyboard-only
navigation, 200% zoom, offcanvas focus return, browser print, and operation with
external network access disabled. Feature-module pages still need to be moved
onto the shared layout as their UI slices are implemented.
