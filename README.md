# KitchenSink ERP

AI-generated educational example. Not production software. This independent
case study is not endorsed by Apache OFBiz. The organization and data are
fictional. The repository owner has not yet selected a license for this work.

The walking skeleton and first CRM slice implement a local persona selector,
organization rename and audit trail, plus entity-scoped accounts, contacts,
addresses and account merge; this is **not** a complete ERP. The personas are
not authentication, and accounting, tax and other policies are not production
ready. See [implementation status](docs/implementation-status.md),
[architecture](docs/architecture.md), the [business rules and test
matrix](docs/business-rules.md), [data ownership](docs/data-ownership.md) and
the [data dictionary](docs/data-dictionary.md).

## Build and run

Select a JDK from 25 through 27, then execute:

```sh
./mvnw clean verify
./scripts/run.sh
```

The application targets Java 25 bytecode without preview features. The Maven
runtime guard accepts JDKs 25 through 27.

On Windows use `mvnw.cmd clean verify` and `scripts\run.cmd`. The application
listens on `http://127.0.0.1:8080/`; pass `--server.port=8081` to the launch
script to change the port. The distribution is assembled at
`erp-app/target/distribution/` and its own `scripts/` directory can be used
independently. It contains ordinary module jars and bundled Bootstrap 5.3.8;
its license is in `scripts/BOOTSTRAP-LICENSE.txt`. Dependency licenses must be
reviewed before redistribution.

The app stores its H2 file in the repository's `data/` directory when run from
the build; a separately relocated distribution stores it in its own `data/`
directory. Stop the
app before resetting: `./scripts/reset-demo.sh --confirm` (Windows:
`scripts\reset-demo.cmd --confirm`). Reset only targets the default demo
database, not a separately configured datasource. Maven clean does not remove
the repository's `data/` directory. Only one application instance may use the
same database file.

All write forms use CSRF protection; authorization is deliberately only a
local role check. Exposing the server on a network is unsafe. The server
logs a warning if `server.address` is changed from the loopback default.

Spring Boot 4.2.0, Java 25, Maven Wrapper 3.9.11, H2 2.5.252,
Flyway 12.11.0 and JaCoCo 0.8.16 are used. Build and tests may download
dependencies; the running application requires no external services.
