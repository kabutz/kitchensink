<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Demo-data loader engine

AI-generated educational example. Not production software. Implements issue #822
(REQ-0002-R1 to R4). The engine loads no new business content; later packages add parts.

## Sizes and end date

| Size | Loadable | Products | Customers | Suppliers | Employees |
| --- | --- | ---: | ---: | ---: | ---: |
| Small (default) | yes | 1,200 | 800 | 60 | 30 |
| Medium | yes | 4,000 | 2,500 | 200 | 100 |
| Big | configured only | 12,000 | 8,000 | 600 | 300 |
| Huge | configured only | 60,000 | 40,000 | 3,000 | 1,500 |

`DemoProfile.targets()` holds all target counts of the REQ-0002 table (totals over the
three companies; `DemoTargets.share` splits them). Standard and Large no longer exist.
Loading stays an explicit action. Size and end date come from the page or from
`--erp.demo.profile` and `--erp.demo.end-date`. The end date defaults to the clock's
current day, may be any earlier day and never the future. History covers the 24 months
up to and including it (`DemoRun.historyStartsOn()` to `DemoRun.endDate()`).

## Parts, status and recovery

A load is the ordered list of `DemoPart` beans (`@Order`). Convention: one class per
business area, registered as one bean, so packages do not edit the same file. Parts use
only public module operations. Each part runs in its own transaction together with its
status row in `demo_load_part` (migration `V25002`); `demo_load` holds the load state.
The manifest (`demo_seed_run`) is written only after every part has committed.

* A failed part rolls back completely; the failure is recorded and the load is `FAILED`.
* Repeating the call with the same size and end date skips committed parts and runs the
  rest, so nothing is duplicated. Another size or date on an unfinished or completed load
  is rejected; use a fresh database.
* Repeating a completed load returns the manifest and runs no part.
* Calls are serialized with an in-process lock (single-process file-H2 deployment).

`DemoDataService.progress(actor)` returns state, current part, parts completed, part
count, records loaded and the completed fraction; it is committed independently, so it can
be read while a part is running.

## Determinism

`DemoLoadContext.random(partKey)` returns a `SplittableRandom` seeded from version, size,
end date and part key. Parts must not read the wall clock; they use `endDate` and the
controlled `Clock`.

## Measured load time

Measured on Java 25 in the agent container (2 CPUs, in-memory H2), values vary by machine:

| Measurement | Result |
| --- | --- |
| Small load, framework with one trivial part (`DemoLoadTimingTest`) | 1 ms |
| Small load, three master-data parts incl. 26 scenarios (`DemoDataDeterminismTest`, two loads) | about 20 s each |
| Medium load, three master-data parts (`DemoDataMediumProfileTest`, including context start) | about 21 s |

The framework adds no measurable cost; the Small budget is spent in the content parts.
