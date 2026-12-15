<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Pricing

AI-generated educational example. Not production software.

`erp-pricing` is a named JPMS module that provides entity-scoped price books,
contract prices, dated promotions and coupons, tax rules, FX observations,
shipping estimates and a non-posting quote simulator. Its direct first-party
business dependencies are platform, CRM and Catalog. It reads CRM account and
Catalog SKU data through their public APIs; it owns and writes only the pricing
tables. The application adds pricing routes and discovers migration V04001.

## Local workflows

Use the **Pricing workbench** from the dashboard. Setup commands and lifecycle
changes are administrator-only; readers with access to the selected entity can
search and simulate. Server-side checks remain authoritative, and successful
mutations use local transactions, shared platform audit events, CSRF and
post/redirect/get feedback.

1. In **Product catalog**, create a product and activate its SKU.
2. Create a draft price book for a channel, currency and optional CRM customer.
   Add a SKU price and optional volume tiers, inspect the book detail, then
   activate the book. An empty book cannot be activated. ACTIVE books are
   immutable and can be closed; CLOSED is terminal.
3. Configure draft promotions and coupons with inclusive effective dates.
   Activate them before use; they can be closed but cannot be reopened.
4. Configure tax categories and non-overlapping dated rates, FX observations,
   shipping estimates, and optional account/SKU contract prices.
5. Open **Price simulator**. Select an active book, quote date, ISO country,
   target currency, optional CRM account and coupon. Enter up to 50 distinct
   lines as `SKU-ID:quantity;SKU-ID:quantity`. The result includes line and
   quote calculation traces. It creates no persisted quote, order, stock
   reservation, tax filing or accounting entry.

Migration V04001 seeds `STANDARD` at 19% exclusive tax, `ZERO` at 0%,
synthetic 2024 EUR/USD 1.08 and EUR/GBP 0.85 observations, and a synthetic
B2C/DE/EUR shipping estimate of EUR 4.90 plus EUR 0.002 per gram, free at
EUR 75 discounted merchandise net. These are teaching fixtures, not current
or jurisdictionally valid rates. Administrators may create additional
entity-scoped configuration.

FX observations are scoped to one entity and a distinct supported EUR/GBP/USD
source-target pair. Each pair and effective date may be recorded once per
entity; an exact or conflicting replay is rejected without replacing the
stored rate or adding an audit event. The entity functional currency does not
need to appear as either side of a supported FX pair.

## Calculation policy

See `docs/business-rules.md` for rule IDs, test evidence and the feature matrix.
The simulation date selects active dated rules; both start and end dates are
inclusive. Automatic promotions outside their effective dates are ignored; a
supplied coupon must be active on the quote date or simulation is rejected.

- A matching account/SKU contract price has priority over the price book and
  its volume tiers and markup. Contract amounts are interpreted in the selected
  book currency.
- Otherwise, use the book price or the greatest volume-tier minimum not greater
  than quantity. Apply the book's percentage markup to that unit price and
  round the result to cents HALF_UP. Multiply by quantity and round the line
  subtotal to cents HALF_UP.
- At most one active, in-period, matching automatic promotion is selected per
  line: priority descending, then promotion code ascending, then ID ascending.
  Percent discounts apply to line subtotal; fixed promotion values apply per
  unit. Both are capped at the line subtotal.
- Coupon percentages apply to the amount remaining after the automatic
  promotion. A fixed coupon is allocated proportionally across eligible
  remaining line bases; non-final shares round to cents HALF_UP and the final
  eligible line receives the remainder. If the selected promotion is
  stackable, both discounts apply. Otherwise the line receives only the
  larger discount; ties favor the promotion and the trace identifies the tie
  separately from a smaller coupon discount.
- Inclusive tax treats the discounted amount as gross and extracts tax using
  `gross × rate / (100 + rate)`, rounded to cents HALF_UP. Exclusive tax treats
  the amount as net and adds `net × rate / 100`, rounded to cents HALF_UP.
- Shipping uses `flat fee + per-gram fee × total quoted weight`; a free-shipping
  threshold compares discounted merchandise net before tax. Shipping receives
  its configured tax rule.
- FX requires the latest explicit source-to-target rate on or before the quote
  date. No inverse or provider lookup is attempted. Each displayed monetary
  amount is converted independently and rounded to cents HALF_UP; displayed
  converted totals sum those rounded components.

For example, a quantity of 5 at an EUR 80 tier price in a book with 10% markup
has an EUR 88.00 unit price and EUR 440.00 subtotal. A stackable 10% promotion
discounts EUR 44.00; a fixed EUR 5 coupon makes total discount EUR 49.00. The
EUR 391.00 discounted net has EUR 74.29 exclusive tax at 19%, for EUR 465.29
gross. The free-shipping threshold is met. At the seeded EUR/USD rate of 1.08,
the displayed quote total is EUR 465.29 × 1.08 = USD 502.51 after cent rounding.

Catalog bundle SKUs can be priced directly like any other SKU. Their price-book
item and tax category are the commercial bundle price; the simulator does not
expand Catalog component relationships into separately taxed/discounted lines
or reserve component stock. This avoids inferring tax treatment or inventory
effects from product-master relationships. Any future component fulfilment
belongs to inventory and prompt-23 orchestration.

## Verification

`PricingServiceTest` exercises the service against H2 and Flyway with the real
platform, CRM and Catalog APIs. `PricingWebTest` renders the workbench and
simulator and checks a write/redirect flow. `DistributionIT` exercises the
packaged named-module app and quote persistence across restart. Root verification
is `JAVA_HOME=$(/usr/libexec/java_home -v 25) ./mvnw clean verify
javadoc:javadoc javadoc:aggregate`.

Financial values, tax rates, FX values and shipping estimates are synthetic
course examples. This module is not production accounting or tax software and
does not transmit data to an external pricing, tax, shipping, FX or sales
system. Review dependency notices and select a repository license before
redistribution.
