<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Foundation module

AI-generated educational example. Not production software.

`org.kitchensink.erp.foundation.api` contains shared immutable contracts. `Actor`
represents the freely selected local teaching persona and role; it is not an
authentication credential. `EntityId` is a positive persisted entity key.
Existing module APIs that currently expose primitive entity IDs remain unchanged;
new cross-module contracts may use `EntityId` where it improves type safety.

`Money` pairs `BigDecimal` with an ISO `Currency`. Construction and arithmetic
are exact and do not round; callers select a scale and `RoundingMode` at the
documented business boundary. Addition and subtraction reject different
currencies. For example, `19.995 EUR` rounded to two places with `HALF_UP` is
`20.00 EUR`; adding two unrounded values retains `39.990 EUR`.

`Quantity` pairs an exact `BigDecimal` with an uppercase unit code. Signed
values are permitted for movement deltas. Arithmetic requires identical unit
codes; it does not convert units or round. Catalog owns unit definitions and
conversion policies.

`PageRequest` is zero-based, with page indexes from 0 through 1000 and sizes
from 1 through 100. `Page<T>` snapshots its items and reports whether another
page is available. Existing APIs retain their established paging signatures
until changed through a separately reviewed compatibility decision.

Business dates use `java.time.LocalDate`; event timestamps use UTC
`java.time.Instant`; time-dependent services accept an injected
`java.time.Clock`. `AuditTrail` is the shared append-only write contract.
Platform implements it through `PlatformService`; append calls participate in
the caller's transaction and retain Platform's authorization and validation
rules.
