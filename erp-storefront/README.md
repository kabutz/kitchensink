<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Storefront

AI-generated educational example. Not production software.

## Current slice

Storefront reads only active Catalog SKUs published to B2C, with optional
family/category facets applied by Catalog before pagination. It stores carts
and wish lists per local persona and entity, and requests current prices, coupon
allocation, taxes, shipping and optional FX from `PricingService`. The available
quantity shown is refreshed from `InventoryService`; it is not reserved. Cart
lines store SKU and quantity, not a price snapshot. Each preview and checkout
recalculates through Pricing, and checkout rechecks current Inventory before
writing its snapshot. Cart quantities must be positive, no greater than
999.999 and have at most three decimal places.

Checkout records an idempotent local payment outcome with immutable quoted
line/total snapshots, including source and target currencies. A decline creates no Sales order. An approval is
`APPROVED_PENDING_WORKFLOW`; it is not a paid order, does not post money, does
not reserve stock and must not be presented as completed. This is the safe
intermediate state required until Workflow owns checkout orchestration and
atomically creates a Sales order and stock reservation. Retry keys are scoped
to entity and persona; exact retries return the original snapshot, while
changed cart or payment terms with the same key are rejected. A declined
checkout is terminal for that key: an exact retry returns the same decline, a
same-key change to approval is rejected, and a new attempt requires a new key.
Checkout history is scoped to the current local persona and entity, ordered
newest-first, and retains customer, price-book, quote date, coupon, destination,
currencies, line amounts and total.

The service also exposes a complete financial-source overload for an account
checkout and a persona-scoped `checkoutSource` read. It requires current
same-entity billing/shipping address revisions and a target currency equal to
the entity's functional currency, and captures immutable account, address,
line, shipping, tax and FX evidence. The only local shipping estimate option is
`STANDARD_DELIVERY`; it does not represent a shipment. V21003 stores version-1
source extensions without backfilling legacy simulations, which remain
ineligible for this read. The current web checkout still uses the original
simulation API; neither API creates a Sales order, payment or reservation.
Downstream consumers must reject `DECLINED` and independently validate the
captured source; Sales/Workflow, settlement, return and refund behavior remain
separate implementation gates.

The local persona model has only Administrator and Viewer roles. The
Administrator can change cart, wish-list and checkout state; Viewers can browse
their accessible entity read-only. This is a classroom convenience, not a
shopper-authentication system. An optional CRM account ID is validated through
the CRM public API. A prior approved B2B checkout can rebuild the same
persona's basket; it cannot clone or create a Sales order.

## Rules and lifecycle

* `SF-001`: only active, published B2C SKUs appear in search and product detail.
* `SF-002`: cart and wish-list state is scoped by entity and local persona;
  reads require entity access, only the Administrator may mutate, and quantity
  validation is `0 < quantity <= 999.999`, scale at most 3.
* `SF-003`: every preview and checkout recalculates current prices and tax via
  Pricing; no browser-submitted price or previous preview is trusted.
* `SF-004`: checkout rechecks current Inventory availability and rejects a
  cart line that exceeds it before storing a checkout or audit event. The read
  is not a reservation and cannot protect against a later concurrent sale.
* `SF-005`: request-key retries are idempotent only when the cart and payment
  inputs match exactly.
* `SF-006`: a decline creates no successful order; approval remains pending
  Workflow and has no financial or stock side effects.
* `SF-007`: B2B basket rebuild uses only an approved same-persona checkout
  snapshot with a CRM account and does not create an order.
* `SF-008`: checkout history retains customer, price book, quote date, coupon,
  destination, currencies, line amounts and total. Line discounts remain in
  the source price-book currency.
* `SF-009`: product and checkout history pages use zero-based pages 0–1000 and
  sizes 1–100; checkout history is newest-first.
* `SF-010`: cart, wish-list and checkout writes use the caller's transaction
  with their Platform audit entries. An exact concurrent retry is serialized
  by the persona/entity cart lock and records only one checkout.
* `SF-011`: optional family and category codes filter active B2C search results
  exactly and case-insensitively. Blank facets are ignored; Catalog applies
  both filters before pagination.
* `SF-012`: complete financial sources require a current same-entity CRM
  customer and billing/shipping address revisions, and target currency equal
  to the entity's functional currency. Pricing supplies captured source/target
  amounts, FX, tax and shipping evidence; Storefront performs no conversion,
  payment, reservation or order write.
* `SF-013`: only complete version-1 sources are readable through the source
  API, and only by their original persona/entity. Legacy rows are not
  reconstructed; exact retries return the original source, conflicting
  retries fail, and declines remain non-consumable.

Checkout is immutable at creation: simulated outcomes do not transition later.
The only statuses are `DECLINED` and `APPROVED_PENDING_WORKFLOW`. Cart and
wish-list contents can be changed or removed; neither has a financial or
inventory lifecycle. Declined outcomes cannot rebuild a basket; an approved
B2B snapshot can rebuild the same persona's basket while retaining its
original quantities, but the next checkout must be repriced.

Pricing owns calculation formulas and rounding. As a worked example, two
units at EUR 25.00 give EUR 50.00 merchandise before a EUR 5.00 coupon;
illustrative 20% VAT on EUR 45.00 is EUR 9.00. A EUR 2.00 net shipping fee
with the same VAT is EUR 2.40 gross, so the Pricing quote is EUR 56.40.
With a recorded EUR/USD rate of 1.10, the quote snapshot converts the
merchandise net to USD 49.50, tax to USD 9.90, shipping gross to USD 2.64 and
the total to USD 62.04. The persisted line discount remains EUR 5.00 and its
source currency is retained separately from the target currency. Storefront
persists Pricing's result and does not calculate a second price.

## Feature-to-rule-to-test matrix

| Feature | Rules | Test evidence |
| --- | --- | --- |
| Active B2C publication search, family/category facets, detail, availability, paging and empty/error screens | SF-001, SF-007, SF-009, SF-011 | `StorefrontServiceTest.catalogCartWishlistAndQuantityBoundaries`, `StorefrontWebTest.catalogAndCheckoutHistoryRenderForViewer` |
| Persona/entity cart and wish-list ownership, add/remove and quantity boundaries | SF-002, SF-007, SF-010 | `StorefrontServiceTest.catalogCartWishlistAndQuantityBoundaries`, `StorefrontServiceTest.cartAndAuditRollBackTogether` |
| Server-authoritative quote, coupon, tax, shipping and FX totals | SF-003 | `StorefrontServiceTest.quoteCheckoutHistoryAndB2bRebuild`, `StorefrontServiceTest.authoritativeCartRefreshUsesCurrentPriceAndAvailability` |
| Stale stock rejection, simulated decline/approval, exact retries and historical snapshots | SF-004, SF-005, SF-008 | `StorefrontServiceTest.quoteCheckoutHistoryAndB2bRebuild`, `StorefrontServiceTest.authoritativeCartRefreshUsesCurrentPriceAndAvailability`, `StorefrontConcurrencyTest.simultaneousExactRetryCreatesOneCheckout` |
| Complete financial-source amounts, FX/tax evidence, functional currency and CRM address snapshots | SF-012 | `StorefrontCheckoutSourceTest.persistsCompleteSourceAndExactRetryAfterAddressChange`, `StorefrontCheckoutSourceTest.sameCurrencySourceDoesNotInventFxEvidence` |
| Source version/read ownership, legacy rejection, decline, conflict, rollback and concurrent retries | SF-013 | `StorefrontCheckoutSourceTest.rejectsLegacyAndCrossPersonaOrEntitySourceReads`, `StorefrontCheckoutSourceTest.rejectsInvalidSourcesAndKeepsDeclinedAttemptsNonPosting`, `StorefrontCheckoutSourceTest.sourceCreationRollsBackAndConcurrentExactRetryCreatesOneSource` |
| Persona-scoped checkout history, per-persona retries, multi-page results and same-persona B2B basket rebuild | SF-005, SF-006, SF-007, SF-009, SF-010 | `StorefrontPersonaCheckoutHistoryTest.personaCheckoutSearchIsScopedPagedAndRebuildsOnlyItsOwner`, `StorefrontServiceTest.quoteCheckoutHistoryAndB2bRebuild`, `StorefrontConcurrencyTest.simultaneousExactRetryCreatesOneCheckout` |
| Named-module HTTP workflow, CSRF, read-only persona and restart persistence | SF-004–SF-010 | `DistributionIT.storefrontCheckoutPersistsWithoutPostingOrReserving` |

Validation errors and authorization failures leave no partial checkout
snapshot; mutations and audit records join the same transaction. The database
scenario includes an outer-transaction rollback and concurrent exact retry.

## Operator steps

1. Activate a B2C Catalog publication and a B2C Pricing book, tax and shipping
   rules for the selected entity.
2. Open `/storefront`, search for a published item, and add it to the cart as
   the local Administrator persona.
3. Review the current quote, optionally enter a CRM customer and coupon, select
   a destination and target currency, then choose a payment simulation result.
4. Open checkout history. Approved simulations explicitly remain pending
   Workflow; no invoice, payment or stock movement was created.

No card number, security code, expiry, bank data, external network call or real
payment service is present. Storefront migrations `V21001`–`V21003` own only
Storefront tables. Catalog, Pricing, CRM and Inventory references are validated through their public APIs;
Storefront does not read or write their tables.
