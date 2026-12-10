# Local demo guide

AI-generated educational example. Not production software.

Start the application as described in the root README. The first page shows
the fictional organization. A new session starts as Viewer; select
Administrator and submit the persona form to reveal the rename form and audit
trail. Renaming requires a nonblank name of at most 200 characters. The
change and its audit event are committed together, and both survive restart.
Switch back to Viewer to hide the administrative controls. All personas can
be selected freely; this is a teaching convenience, not secure login.

If the page is unavailable, check Java 25, the build result, the port and
startup logs. To use a different local port, supply `--server.port=8081` to
the launch script. If H2 reports that its database is locked, stop the other
instance; do not remove its data while it is running. Stop the application
before using the explicitly confirmed reset command in the README.
