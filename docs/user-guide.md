# Local demo guide

AI-generated educational example. Not production software.

Start the application as described in the root README. The first page shows
the fictional organization. A new session starts as Viewer; select
Administrator and submit the persona form to reveal the rename form and audit
trail. Renaming requires a nonblank name of at most 200 characters. The
change and its audit event are committed together, and both survive restart.
Switch back to Viewer to hide the administrative controls. All personas can
be selected freely; this is a teaching convenience, not secure login.

Administrators can select **Search all audit events** to search descriptions
case-insensitively. The search treats punctuation, including `%` and `_`, as
literal text. Results are newest first in pages of ten; previous/next links
retain the search. Because the list is live, new events can shift page
boundaries while browsing. The search accepts up to 100 characters and
supports at most 1,001 pages.

The entity chooser defaults to KitchenSink Europe. Administrators may create
another fictional legal entity with a unique uppercase reference and EUR, GBP
or USD functional currency; creating one records an audit event. Administrators
can select any entity and grant or revoke viewer access to each non-default
entity. Existing and newly created entities initially grant viewer access; the
viewer always has access to the default entity. If a viewer's selected entity
is revoked, the next dashboard visit selects the default instead. Administrators may rename the selected entity;
its reference and functional currency cannot be changed. The choice remains
in the current session, but a new session starts with the default entity. These
freely selectable personas are not authentication or a production security
boundary.

Administrators can change the selected entity's display time zone from UTC to
an available Java region ID such as `Europe/London`. Both the dashboard and
notification search display creation times in that zone, including daylight
saving where applicable. Existing event instants do not change; the global
audit trail continues to show UTC.

Administrators can open **Configuration snapshot history** from the job
console and run a synchronous count of open fiscal periods and active and
inactive locations and organizational units. The results are historical,
entity-scoped snapshots, not a financial or stock validation. Each request
records a new completed run. The job and audit roll back together on error;
failed attempts are not retained in job history. History is paged in tens.

Use **Local attachments** to list, search by literal filename substring or
download files for the selected entity.
Administrators can upload files between 1 byte and 1 MiB. Names must start
with an ASCII letter or digit and use only letters, digits, dots, underscores
or hyphens; paths and consecutive dots are rejected. Files are stored in the
local database and are not scanned for malware. Downloads are forced as
attachments; only open files from sources you trust. Uploads above the container
limit receive HTTP 413. Administrators may archive files to prevent downloads
and restore them later; archived metadata remains visible. Permanent deletion,
versioning and links to business documents are not yet available.

Administrators can create and rename organizational units within the selected
entity and move them between top level and other units. References are unique within the
entity. A unit cannot be moved below itself or one of its descendants. Both
personas can see units in entities they can access; unit hierarchy does not
grant or restrict access. Administrators can deactivate or reactivate units;
inactive units remain visible and editable. Status is informational: children
are unaffected and active units can still be placed under an inactive parent.

Either persona can see the selected entity's locations. Administrators may
create a location with a per-entity uppercase reference and a name; the same
reference can be used in a different entity. Locations are not linked to stock
workflows. Administrators can set or clear a display address and rename a
location, deactivate it, or reactivate it. Inactive locations remain visible;
their state does not yet constrain stock transactions.
Administrators may assign a location to an organizational unit in the same
entity or leave it unassigned. The assignment is informational and can include
inactive units or locations.

Administrators can send a local notification to either persona within the
selected entity. The recipient sees the newest 100 notices for that entity
and can mark them read. Switching entity or persona changes the inbox; read
state survives restart. Sending and the first read are audited. This is an
in-app simulation and does not send email or make outbound connections. Use
**Search all notifications** to search the current inbox by case-insensitive
literal message text, including `%` and `_`. Results use pages of ten and can
shift when new notifications arrive; marking one read returns to the dashboard.

Administrators can create a document number series in the selected entity.
For example, code `SALES` and prefix `S-` allocate `S-1`, `S-2`, and so on.
Enter a stable retry key for each logical allocation; resubmitting that key
returns the original number without advancing the series. Use a distinct key
for a different allocation. References are unique within a series, not
necessarily across series. A series stops after 999999999, and the number is
only durable after its transaction commits.

Administrators can create a fiscal period for the selected entity using ISO
dates such as `2028-01-01`. Both boundaries are inclusive; periods cannot
overlap, including with closed periods. Closing an open period is irreversible.
This currently configures the calendar only: closing a period does not enforce
posting restrictions because posting workflows do not yet exist.

If the page is unavailable, check Java 25, the build result, the port and
startup logs. To use a different local port, supply `--server.port=8081` to
the launch script. If H2 reports that its database is locked, stop the other
instance; do not remove its data while it is running. Stop the application
before using the explicitly confirmed reset command in the README.
