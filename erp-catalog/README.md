<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Catalog

AI-generated educational example. Not production software.

`erp-catalog` owns entity-scoped product families, categories, units,
attributes, products/SKUs, packaging, relationships, local product images and
channel-specific catalog publications. The public contract is
`CatalogService`; `JdbcCatalogService` owns explicit SQL and local transaction
boundaries. It depends directly on foundation and platform only. Platform
provides entity membership and the shared audit operation; catalog never writes
platform-owned tables.

## Local operator workflows

Select **Product catalog** to browse and filter SKUs, set up families,
attributes, category nodes and conversion units, and create a draft product.
Open a SKU to review attributes, lifecycle history and packaging; create
variants, compatibility relations, packaging and local images there. Use
**Compare** with two to four SKU IDs for a side-by-side view. **Catalog
publications** manages channel-specific drafts; each draft can include active
SKUs before activation. Channel pages show only currently eligible active
SKUs. Channel search can combine literal text with exact family and category
facets; Catalog applies those filters before bounded pagination. **CSV import**
offers an explicit dry run and an all-or-nothing import.
Every write is administrator-only, requires the application's CSRF token and
records a platform audit event in the same transaction.

All data is local to the selected legal entity and H2 database. Images are
stored as bounded database blobs; no file path is derived from a submitted
filename. No catalog operation changes inventory, pricing, sales, accounting,
or an external channel; downstream effects remain with their owning modules and
the workflow boundary.

`CatalogService.productBaseUnit` returns the configured base unit for an
entity-owned product. Consumers resolve the SKU's product through the public
Catalog contract and use `convertQuantity` for unit conversion; Catalog does not
read or modify Sales records.

## Deterministic rules

Unit factors express the number of base units per configured unit. Conversion
is `quantity × source.factorToBase ÷ target.factorToBase`, only within the same
dimension, rounded to six decimal places using `HALF_UP` at the final division.
For example, `2.5 kg` with factors `kg=1` and `g=0.001` converts to
`2500.000000 g`; `1 unit` with source factor `1` and target factor `6` converts
to `0.166667 target units`.

Product and SKU identities are entity-unique. An optional barcode is stored on
the default each-package record and shares an entity-wide uniqueness constraint
with other packaging barcodes. Variants require at least one family attribute;
required attributes and configured allowed values are validated before writes.
Variant identity sorts attribute IDs and compares values case-insensitively.
Dimension values are nonnegative and permit at most three decimal places.
Packaging quantity and bundle component quantity are positive and permit at
most six decimal places.

SKU transitions are `DRAFT -> ACTIVE|INACTIVE`,
`ACTIVE -> INACTIVE|DISCONTINUED`, and
`INACTIVE -> ACTIVE|DISCONTINUED`. `DISCONTINUED` is terminal. Repeating the
current state is a no-op. Publications transition from `DRAFT` to `ACTIVE` or
`CLOSED`, and from `ACTIVE` to `CLOSED`; `CLOSED` is terminal. A publication
can activate only when it contains an active SKU. A publication's included
SKU list remains readable for draft review and historical inspection, while
channel search requires an active publication and active SKU. Optional family
and category facets compare normalized codes and are applied before paging.

Only bundle-component and supersession edges are cycle-checked; bundle
components require a positive quantity. Compatibility and alternate relations
are directional records and do not imply stock availability or automatic
substitution. Local images accept PNG, JPEG, GIF or WebP content with a
1-byte–1-MiB limit.

CSV header is exactly
`sku,name,familyCode,categoryCode,unitCode,trackingPolicy,barcode,attributes`.
Rows create draft products with zero dimensions. Quoted commas and doubled
quotes are supported; attributes use `CODE=value;CODE=value`. A dry run never
writes. Any invalid row prevents the entire import; successful imports and
their audit events commit in one transaction. If a persistence constraint
fails after row creation begins, the entire batch rolls back, including product,
SKU, packaging, attribute, lifecycle-history and audit writes.

## Verification

Feature rules are indexed in [`../docs/business-rules.md`](../docs/business-rules.md).
The migration is `V03001__catalog_product_master.sql`. Schema ownership is in
[`../docs/data-ownership.md`](../docs/data-ownership.md), and implementation
progress and measured build results are in
[`../docs/implementation-status.md`](../docs/implementation-status.md).
Focused database and MVC tests cover channel facet combinations, validation and
pagination along with the other product rules. They use the actual migrations.
The packaged acceptance test uses the flat distribution on the named module path, a
temporary file database, CSRF/session workflows and restart persistence.
