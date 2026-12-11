# Logistics status

AI-generated educational example. Not production software.

Branch: feature/logistics. Base: 16edff5a74faaed8de5af7254879f4acc808d6e3.
Worktree verified: /Users/heinz/git/kitchensink-logistics. Port reserved: 8084.
No application server or persistent runtime database started.

## Starting inventory

- Inventory PARTIAL: JDBC service, public API, V06001, warehouse/stock/receipt/
  reservation/transfer/count/valuation/trace pages and database/MVC tests exist.
  Existing tests cover FIFO, conversion, serial duplication, transfer, return,
  count and concurrent issue. Completion claims require independent verification.
- Procurement PARTIAL: supplier sourcing/PO/receipt/return API, JDBC persistence,
  pages and tests exist. Receipt is a purchasing record, not physical receipt.
- Fulfillment PARTIAL: wave/parcel/shipment/tracking/return API, JDBC persistence,
  pages and tests exist. Full reservation identity/accounting review remains.
- Integration BLOCKED: workflow module and owner-accepted posting/partial consume
  contract absent from this baseline. See contracts.md for concrete requests.

## Current slice

INV-IDEM-01: receipt posting returns the existing movement on a POSTED retry under
its existing entity lock. Concurrent database test checks same event ID, ten units,
one movement, one FIFO layer, value 400.00 and denied viewer retry.
No schema, shared wiring, dependency or journal change.

Verification in progress: Java 25 focused clean verify. Initial default-Java-27 run
was stopped due to unsupported JaCoCo instrumentation. Subsequent verify reached
Catalog tests (12 passed) but report generation failed on execution data from that
run; clean verify removes generated build output before rerunning. No tests or
coverage gates disabled. Final counts pending.

Focused result: `JAVA_HOME=/Library/Java/JavaVirtualMachines/jdk-25.jdk/Contents/Home
./mvnw -pl erp-inventory -am clean verify` PASS, 2026-12-11. Inventory: 9 tests,
0 failures/errors/skips; Catalog: 12 tests, 0 failures/errors/skips. Inventory
JaCoCo 82.08% lines and 57.08% branches; required branch/business coverage targets
remain unmet. Root full reactor, module-path smoke, Javadoc, upgrade migration
and end-to-end posting have not been verified in this checkpoint.
