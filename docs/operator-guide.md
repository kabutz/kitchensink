<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Local operator guide

AI-generated educational example. Not production software.

This guide covers the default, local KitchenSink application. For business
screens and feature-specific workflows, see the [user guide](user-guide.md).
The selectable personas are teaching conveniences, not authentication. Never
expose this application or its database to untrusted users.

## Start the application

Use JDK 25 (the Maven guard also accepts JDKs 26 and 27) and run from the
repository root:

```sh
./mvnw -B -pl erp-app -am package
./scripts/run.sh
```

On Windows, use `mvnw.cmd -B -pl erp-app -am package` and `scripts\run.cmd`. The default
local address is `http://127.0.0.1:8080/`; the app remains bound to loopback.
To select another local port, pass `--server.port=8081` to the launch script.
The app runs from the packaged JPMS distribution, not from Maven's test
classpath. See the [developer guide](developer-guide.md) for the module-path
details.

For full release verification, use `./mvnw -B clean verify`; it is a release
gate, not the local launch build. The last recorded root run on `1520560`
failed when `DistributionIT.pricingQuotePersistsAcrossRestart` timed out
(12/13 packaged tests passed; the isolated retry passed). A later focused
acceptance attempt on `6107031` failed
`AccountingQaReversalInactiveAccountTest.postedJournalRemainsReversibleAfterItsAccountIsDeactivated`
(19/20 Accounting tests passed) before packaged tests ran. Neither result is
current green evidence; consult the
[acceptance matrix](acceptance-matrix.md) for tested revisions and rerun the
gate on the candidate. The `package` command above assembles the local
distribution without running Failsafe.

The first page selects the local `viewer` persona. Choose `admin` in the
persona selector to reveal administrative operations. Any active local persona
can be selected, so these role checks are not a security boundary.

## Load fictional demo data

Ordinary application startup does not seed data. To load it explicitly:

1. Select the `admin` persona.
2. Visit `http://127.0.0.1:8080/demo-data`.
3. Choose `Small (default)` for the quick dataset or `Medium`. Big and Huge are
   configured but cannot be loaded until their content packages exist.
4. Keep the proposed end date (today) or choose any earlier day. History covers the
   24 months up to and including that day.
5. Submit **Load fictional demo data**. Then select `DEMO-MFG`,
   `DEMO-WHOLESALE`, or `DEMO-RETAIL` in the entity switcher.

The sizes are opt-in and deterministic. Small seeds 1,200 SKUs, 800
customers and 60 suppliers; Medium seeds 4,000 SKUs, 2,500 customers and
200 suppliers. Both include the same curated scenarios, not a volume-scaled
financial history. The load runs in named parts, each in its own transaction; if it
fails or is interrupted, repeat it with the same size and end date to continue
without duplicates (see the [loader engine notes](demo-data-loader.md)). See the [Demo Data module guide](../erp-demo-data/README.md) for exact
counts, scenario details, and what is deliberately not posted.

An identical size/end-date/recipe retry in the same database returns its saved
manifest without repeating the seed. A different size or end date is rejected;
use a separate fresh database for another variant. Seeding does not reset or
replace existing data. The command-line alternative is to start with
`--erp.demo.profile=SMALL` or `--erp.demo.profile=MEDIUM` and optionally
`--erp.demo.end-date=2026-01-01` (default: today; `erp.demo.reference-date` is
still read as an alias); ordinary launches without those
properties do not seed.

## Back up and restore local data

The default H2 file is `data/kitchensink.mv.db` under the working data root.
When running from the repository root, that is the repository's `data/`
directory. A relocated distribution uses its own `data/` directory. Only one
application instance may use a given database file. If you need a second local
instance, use both a different port and a different file, for example:

```sh
./scripts/run.sh --server.port=8081 --spring.datasource.url=jdbc:h2:file:./data/kitchensink-8081
```

Do not point two processes at the same H2 file.

For a reliable backup, stop the application cleanly, then copy the entire
working `data/` directory to a private backup location. Restore only while the
application is stopped: preserve the current directory, place the backup in
the same data root, then restart. Do not copy a live H2 file, edit it directly,
commit it to Git, or use reset as a way to change seed profiles.

To intentionally reset the default demo database, stop the application first
and use the guarded script:

```sh
./scripts/reset-demo.sh --confirm
```

On Windows, use `scripts\reset-demo.cmd --confirm`. The script deletes only
`kitchensink.mv.db` and `kitchensink.trace.db` in the data root it resolves;
it does not reset a separately configured datasource. A reset is destructive
and cannot be undone without a backup. Never delete or replace database files
while an app instance may still hold them open.

### Transition to the licensed migration baseline

The one-time addition of SPDX comments to existing Flyway migrations can
change their checksums. A database made before that change may fail Flyway
validation; repeatable migrations may also become eligible for reexecution.
For a disposable development database, the preferred transition is to stop the
application, back up any data you want to keep, and use the explicit reset
procedure above only after confirming the resolved database is disposable.
Start the application again to create the schema from the licensed migrations.
For a separately configured datasource, establish its actual path and obtain
the owner's authorization before taking any destructive action; the default
reset script does not reset it. Never reset another agent's database.

If a database must be retained, preserve a stopped backup and ask the owner to
authorize a deliberate administrative Flyway repair. Before any such repair,
compare every affected migration with its previously applied version and
establish that the only differences are the licensing comments. Use the same
Flyway version, datasource and complete migration locations configured by the
application; an administrator must review and run the appropriate repair
command. This repository does not configure a Flyway repair command. Do not
repair automatically, disable validation or edit schema history directly.
Afterward validate the migrations and verify startup against the retained
database. Future versioned migrations are immutable again.

## Troubleshooting

- **The build rejects Java.** Select JDK 25–27 and rerun the wrapper. The
  application targets Java 25 without preview features.
- **Port 8080 is already in use.** Stop the other local instance or pass
  `--server.port=8081`; use a different H2 file if two instances must run.
- **H2 reports a lock or the app cannot start.** Stop the other process using
  that file. Do not remove lock files or database files to force startup.
- **The demo page says no seed exists.** Seeding is explicit; select `admin`
  and submit the form once for that database.
- **The selected persona gets HTTP 403.** Use the local `admin` persona for
  the administrator-only demo page. This is a demo role check, not login.
- **Flyway reports a checksum or migration-order problem.** Preserve the
  database and startup logs, stop further writes, and ask the project owner
  for an upgrade-path decision. Do not use `repair`, baseline, or out-of-order
  migrations to hide the failure.

The documented Windows commands are provided by the repository, but Windows
runtime verification is not claimed for this handover. The current documented
and exercised environment is macOS with JDK 25; release status and remaining
verification gaps are recorded in the project issue and acceptance matrix.