<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Supplier catalog item code collision

AI-generated educational example. Not production software.

PROPOSED correction to unchanged
`org.kitchensink.erp.procurement.api.ProcurementService.setSupplierCatalogItem(Actor,
long,long,long,String,String,BigDecimal,String,int) -> long`.
PROC-CAT-01 / PC-004: supplier-item codes remain unique within an entity/supplier;
the same code for a different supplier remains valid. Both insert and replacement
of the current supplier/SKU snapshot must translate a unique-code collision into
IllegalArgumentException with the same friendly error. A rejected replacement
preserves ID, price/unit/currency/lead-time/name snapshots and audit history. After
correction, updating the same supplier/SKU retains its ID. No new retry semantics,
rounding, schema, public signatures, module registration, stock or journals.

Commands retain ADMIN/entity/supplier/SKU checks and the existing REQUIRED
transaction/entity lock. Verify collision on insert and update, normalized codes,
independent supplier scopes, unchanged snapshots/audit, valid update recovery and
real POST error/correction. External acceptance remains pending.
