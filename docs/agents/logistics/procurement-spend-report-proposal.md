<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Procurement spend report — proposed definition

AI-generated educational example. Not production software.

- **Work package:** KS-REC-375 / issue #1225; parent #218.
- **Status:** **PROPOSED, documentation only.** No report, API, schema, or accounting policy is implemented or accepted by this document.
- **Source audit:** public API and specification review at `origin/master` `84bab032ccff4790421b5a55e0ebdebff38209e5`.
- **Scope:** one legal entity. Procurement commitments and receipts are distinct context from recognized Payables PO-invoice spend; do not add them together.

## Recommendation

Name the primary measure **posted PO invoice net spend**. For one entity and an inclusive `LocalDate` interval, sum the net amounts of posted Procurement purchase-order invoices dated in the interval, then subtract the net amounts of posted Payables credit notes dated in the interval and linked to those PO invoices. Group by supplier and currency. This is a document-based purchasing flow, not cash paid, PO commitment, inventory cost, receipt accrual, or a claim that the value reconciles to the general ledger.

Show the following as separate, clearly labeled context rather than adding them to spend:

1. **Current open PO pipeline:** the existing `ProcurementService.purchasePipeline` aggregate, grouped by each PO's source currency. It has no historical `asOf` parameter.
2. **Received source-value evidence:** receipt-date quantities and available receipt-time source extensions, grouped by source currency and valuation status. It is not a functional-currency stock value or an accounting posting.
3. **Invoice-to-receipt trace:** Payables' persisted receipt allocations link matched invoice-line quantities to immutable receipt lines. Their `functionalCurrencySourceAmount` is the matched receipt accrual, not invoice net spend; use it for trace/reconciliation, not as a substitute numerator.

Do not present a single “total procurement cost” that adds open commitments, receipts and invoices: these are different points in the order-to-pay lifecycle and may describe the same goods.

## Proposed measure and denominator

For entity `E`, inclusive dates `from..to`, and functional currency `C`:

```text
postedPoNetSpend(E, from, to, C)
  = sum(PO invoice.netAmount
        where invoice.entityId = E
          and invoice.invoiceKind = PO
          and invoice.status = POSTED
          and invoice.currency = C
          and from <= invoice.invoiceDate <= to)
  - sum(credit.netAmount
        where credit.entityId = E
          and credit.status = POSTED
          and credit is linked to a PO invoice
          and credit.currency = C
          and from <= credit.creditDate <= to)
```

Use the immutable supplier identity and display-name snapshot on each Payables document to group by supplier. A credit belongs to the report when its linked invoice is a PO invoice; its date is the credit's own date, even if the original invoice is from another period. A valid credit-only period can therefore be negative. Do not clamp a negative result to zero.

The total is an **additive monetary flow, not a ratio**: its denominator is not applicable. Count each posted invoice and credit document once; do not divide the total by PO count or receipt quantity. If the owner wants supplier share as an optional companion, define it as `supplier postedPoNetSpend / entity postedPoNetSpend × 100` for the same dates and currency. Show no share when the entity denominator is zero or negative, or when the source total is incomplete; never divide by zero or report a fabricated 0%.

Count only immutable `POSTED` PO invoices and `POSTED` credits. Exclude drafts, matched-but-unposted, pending-approval, exception, cancelled, and non-PO `EXPENSE` invoices/credits. Exclude payment amounts and payment-to-invoice allocations: these represent cash settlement, not another purchase. Include net-of-tax amounts, not gross AP amounts; show tax separately only if a later accepted requirement asks for it.

## Date, time zone, currency and completeness

- **Period:** inclusive `LocalDate` values. The recommended operational spend date is the invoice's `invoiceDate` and the credit's `creditDate`; it is not the PO order date, receipt date, payment date, or a guessed posting timestamp. If the owner instead requires GL posting-date spend, an Accounting-owned read with journal dates and reversal events is a prerequisite; do not infer posting dates from a mutable AP balance.
- **Time zone:** invoice, credit, PO, and receipt dates are `LocalDate` source facts and are not shifted through UTC or another zone. Use `PlatformService.entityTimeZone(actor, entityId)` for displaying report-generation instants and any timestamp-derived context. A time-zone change must not reclassify existing document dates. The pipeline is a current read; if a generation timestamp is shown, identify it as the snapshot time, not an historical period-end value.
- **Currency:** posted Payables invoices and payments require the entity's functional currency and do not implicitly convert FX. Therefore the primary posted-spend total uses that currency only. Keep the PO pipeline and receipt source values in their source PO currencies, with one row per currency; never add currencies or convert using approval FX, current rates, or an estimated rate. Foreign-currency receipt evidence may be displayed only in its snapshotted source currency and remains `HELD`, not functional-currency value.
- **Rounding:** use the persisted, two-decimal invoice/credit net amounts for spend and do not round again after summing. The public `PurchasePipelineLine.remainingNet` contract does not specify a rounding boundary; Procurement must define and test whether remaining line extensions round `HALF_UP` to currency cents before summing. Recommendation: round each outstanding line extension once, then sum, consistent with currency-valued source lines. Do not silently choose rounding in Reporting.
- **Zero versus unavailable:** a complete Payables source read with no eligible posted documents is a true zero in the entity's functional currency. A negative credit-only total is a real negative flow. Missing, denied, or incomplete data make that report component `UNAVAILABLE`/“not yet reported,” never zero; a missing receipt summary does not turn a complete Payables spend total into zero. For receipt context, count `UNAVAILABLE` legacy lines separately and mark that subtotal incomplete; do not infer their price from today's PO or catalog. Empty pipeline rows mean no current open commitment rows, not a historical zero.
- **Ledger limitation:** Payables exposes the journal IDs on invoices and credits, but a generic Accounting journal reversal is ledger-only and does not change the Payables document or open balance. The proposed document-date subledger measure must be labeled as such until an Accounting reversal-aware reconciliation read confirms its ledger relationship. Do not advertise a reconciled financial total from invoice status alone.

## Existing public evidence and gaps

| Source | Current integrated public evidence | Limit for the proposed report |
| --- | --- | --- |
| Procurement orders and pipeline: [`ProcurementService`](../../../erp-procurement/src/main/java/org/kitchensink/erp/procurement/api/ProcurementService.java#L94-L124), [`PurchaseOrderLine`](../../../erp-procurement/src/main/java/org/kitchensink/erp/procurement/api/PurchaseOrderLine.java), [`PurchasePipelineLine`](../../../erp-procurement/src/main/java/org/kitchensink/erp/procurement/api/PurchasePipelineLine.java) | `purchasePipeline(actor, entityId)` returns net outstanding committed value and distinct order counts by currency for approved, acknowledged, and partially received orders. Only positive outstanding quantities contribute; tax and landed-cost estimates are excluded. The line exposes ordered, received, cancelled quantities and the current unit price. | It is one current aggregate, not a date-range or historical pipeline. It cannot establish period spend or recover an order's previous price/status at a past cutoff. Its public contract does not state the rounding boundary. |
| Procurement receipts: [`ProcurementService`](../../../erp-procurement/src/main/java/org/kitchensink/erp/procurement/api/ProcurementService.java#L138-L166), [`PurchaseReceiptMatchingSnapshot`](../../../erp-procurement/src/main/java/org/kitchensink/erp/procurement/api/PurchaseReceiptMatchingSnapshot.java), [`PurchaseReceiptMatchingSnapshotLine`](../../../erp-procurement/src/main/java/org/kitchensink/erp/procurement/api/PurchaseReceiptMatchingSnapshotLine.java) | `receiptMatchingSnapshot` provides immutable receipt, order, supplier and line evidence, including `receivedOn`, source currency, quantity/unit, base quantity, unit price, source extension and `AVAILABLE`/`HELD`/`UNAVAILABLE` status. `UNAVAILABLE` legacy values remain null; foreign-currency values are held without conversion. | The snapshot read is administrator-only and one receipt at a time; `searchReceipts` is paged and has no date-range aggregate. The source extension is PO-currency purchasing evidence, not inventory carrying value, a Payables amount, or a journal. |
| Payables PO invoices and credits: [`PayablesService`](../../../erp-payables/src/main/java/org/kitchensink/erp/payables/api/PayablesService.java#L25-L115), [`PayableInvoice`](../../../erp-payables/src/main/java/org/kitchensink/erp/payables/api/PayableInvoice.java), [`PayableInvoiceLine`](../../../erp-payables/src/main/java/org/kitchensink/erp/payables/api/PayableInvoiceLine.java), [`PayableCreditNote`](../../../erp-payables/src/main/java/org/kitchensink/erp/payables/api/PayableCreditNote.java), [`PayableCreditLine`](../../../erp-payables/src/main/java/org/kitchensink/erp/payables/api/PayableCreditLine.java) | Invoice DTOs expose kind, status, supplier, PO, invoice date, currency, net/tax/gross and journal ID. Credit DTOs expose linked invoice, credit date, currency, net/tax/gross and journal ID. `POSTED` is immutable. | Search reads are paged by text/status and do not offer a period aggregate. Reporting must not page every document to calculate an entity total. Credits have no direct supplier-return or receipt-line allocation. `EXPENSE` invoices are not PO spend. |
| Payables receipt allocations and payments: [`PayableInvoiceReceiptAllocation`](../../../erp-payables/src/main/java/org/kitchensink/erp/payables/api/PayableInvoiceReceiptAllocation.java), [`PayablesService`](../../../erp-payables/src/main/java/org/kitchensink/erp/payables/api/PayablesService.java#L67-L155), [`PayablePayment`](../../../erp-payables/src/main/java/org/kitchensink/erp/payables/api/PayablePayment.java) | Invoice-line receipt allocations retain a receipt ID/line, matched base quantity and optional functional-currency receipt-source amount. Payables documents that invoice posting clears available allocated receipt amounts and records the invoice-net variance. Payment records separately expose payment and invoice-allocation amounts. | An allocated source amount is not invoice net. Legacy/unallocated invoice lines can have no receipt allocations. Payment allocations must not be counted as purchase spend. Credits do not preserve equivalent receipt-line allocations. |
| Accounting: [`JournalEntry`](../../../erp-accounting/src/main/java/org/kitchensink/erp/accounting/api/JournalEntry.java), [`JournalStatus`](../../../erp-accounting/src/main/java/org/kitchensink/erp/accounting/api/JournalStatus.java), [`PayablesService`](../../../erp-payables/src/main/java/org/kitchensink/erp/payables/api/PayablesService.java#L67-L79) | A journal read exposes journal date, status, reversal links and lines; Payables exposes the associated journal ID. The Payables contract explicitly says a generic journal reversal does not update the AP invoice/open balance. | No single public read gives a period-level, supplier/PO-attributed spend reconciliation across source invoices, credits and their journal reversals. The report must not join private tables or claim GL reconciliation without an owner read. |
| Platform and Reporting: [`PlatformService.entityTimeZone`](../../../erp-platform/src/main/java/org/kitchensink/erp/platform/api/PlatformService.java#L524-L543), [`ReportingService`](../../../erp-reporting/src/main/java/org/kitchensink/erp/reporting/api/ReportingService.java), [`specs/24-reporting.md`](../../../specs/24-reporting.md) | Platform exposes the entity display time zone. Reporting is read-only and the functional specification requires explicit KPI denominators, zero-data, date/time-zone and currency behavior. | Reporting has no procurement-spend operation. At this baseline `erp-reporting` does not declare direct Procurement or Payables Maven/JPMS edges; add only the allowed edges needed for its public API composition and keep module ownership intact. |

## Worked example

Assume one EUR-functional-currency entity, no FX, and no freight or other landed cost. One acknowledged PO line is 10 EA at EUR 10/EA. Four EA are received on 2030-02-01 at the snapshotted EUR 10 price. The remaining six are amended to EUR 12/EA and received on 2030-02-10. Procurement receipt evidence is EUR 40 and EUR 72, respectively; the receipt source total is EUR 112. The amendment does not reprice the first receipt.

Between the first and second receipts, the open pipeline is six outstanding units at the current EUR 12 price, or EUR 72, in the EUR row. After the second receipt, this order contributes no remaining pipeline. Those are current order/receipt states, not February invoice spend.

On 2030-03-02 the supplier invoice is posted for all ten EA at EUR 12/EA: net EUR 120, illustrative 20% tax EUR 24, gross EUR 144. It has two receipt allocations: 4 base EA / EUR 40 source amount and 6 base EA / EUR 72 source amount. The report counts EUR 120 net spend on the invoice date, not EUR 144 gross and not EUR 112 of receipt-source allocations. Payables' posting contract identifies the EUR 8 net-to-source difference as a price variance; the allocations explain the receipt match and are not an alternate spend numerator.

If a posted credit dated 2030-04-04 credits two units at EUR 12 (net EUR 24, illustrative tax EUR 4.80, gross EUR 28.80), April's net PO invoice spend is negative EUR 24. If it is dated in March instead, March spend is EUR 96. This follows the proposed credit-date rule and does not imply that the credit is linked to a physical return; the current credit contract has no supplier-return identity.

For supplier share, if the same complete period/currency has Supplier A net spend EUR 120 and Supplier B EUR 80, total is EUR 200 and their shares are 60% and 40%. If posted credits make the entity total zero or negative, omit shares while retaining the actual signed supplier amounts.

## Missing producer reads and bounded implementation slices

No implementation is authorized by this proposal. After owner decisions, split future work by ownership; estimates include production and test code separately and keep each production slice below the 1,000-line planning ceiling.

| Slice / owner | Bounded deliverable | Estimate |
| --- | --- | --- |
| 1. Procurement | Publish a read-only, entity-authorized date-range receipt summary by supplier, PO, source currency and valuation status, retaining unavailable/held counts and supplier-return/reversal identity where supported. Specify pipeline line-rounding behavior; keep the existing current pipeline separate from historical snapshots. | 120–190 production LOC; 130–220 test LOC. |
| 2. Payables | Publish a bounded aggregate of posted PO invoice net/tax/gross and posted linked credit net/tax/gross by document date, supplier, PO and currency, including counts and receipt-allocation coverage indicators. It must not count payments, infer missing receipt prices, or use `searchInvoices`/`searchCreditNotes` page walks as the aggregate. | 150–240 production LOC; 180–280 test LOC. |
| 3. Accounting / Finance | Define and publish a source-linked, reversal-aware reconciliation read for Payables PO invoices and credits, with period dates and entity functional currency. Keep generic journal reversal distinct from AP subledger corrections; do not change another module's records. | 100–180 production LOC; 120–220 test LOC. |
| 4. Reporting / Integration | Add the report contract and compose only owner public reads for one entity. Add the required Procurement and Payables Maven/JPMS edges and explicit wiring, then render the summary, current pipeline, receipt evidence, source-completeness state and safe CSV from the same result. | 180–280 production LOC; 180–300 test LOC. |

Procurement has no date-bounded receipt aggregate; Payables has no date-bounded invoice/credit aggregate; Accounting has no combined source-linked reversal-aware producer; Reporting has no report API or direct Procurement/Payables dependency. Platform's entity time-zone read already exists. The first report should not require a historical PO-pipeline read: if the owner requires “pipeline as of period end,” create a separate Procurement slice to preserve order status, line quantity, price, currency, receipts and cancellations at that cutoff rather than trying to reconstruct it from mutable current PO lines.

Minimum future observable coverage: inclusive period edges for invoice and credit dates; exact POSTED-only and PO-only inclusion; non-PO, cancelled, pending-approval and payment exclusions; partial receipts and amended PO prices; allocation amount versus invoice net variance; held foreign and unavailable legacy receipt evidence; multiple currencies with no sum/conversion; zero and credit-only periods; zero/negative share denominators; entity authorization/isolation; reversal after the source date; CSV totals matching the screen; and a realistic invoice/credit reconciliation scenario. These are future tests, not run by this proposal.

## Decisions requested from the owner

| Decision | Alternatives | Recommendation |
| --- | --- | --- |
| Meaning of “procurement spend” | PO commitments; receipt-time source value; posted AP invoices; GL spend. | Use posted PO invoice net less posted PO credits as the primary period flow. Keep pipeline and receipt value as separate context; do not call the primary measure GL-reconciled until Accounting confirms it. |
| Tax basis | Net, tax, or gross. | Use net for spend; expose tax/gross only as separately labeled informational fields if requested. |
| Date basis | PO order date, receipt date, invoice/credit document dates, or Accounting journal dates. | Use inclusive invoice and credit `LocalDate` document dates for this operational report. Require Accounting's journal-date/reversal read if the owner wants a ledger-period report. |
| Time zone | UTC-only or entity display zone. | Keep document-date filtering zone-free; use the entity's configured zone only for displayed instants and generation time. |
| Receipt and return treatment | Treat receipt value as spend; net physical returns; or net posted credits. | Use posted credits on their own dates to adjust invoice spend. Show receipts separately; do not infer that a credit is a physical return or that a Procurement return created a credit. |
| Currency | PO currencies, entity functional currency, or converted group currency. | Posted spend only in entity functional currency; show pipeline and receipt evidence separately by their PO/source currencies. No implicit FX conversion. |
| Denominator | No ratio; average per order; supplier share. | Keep the spend total additive with no denominator. If a share is requested, divide supplier net spend by the same-period, same-currency entity total and suppress it when the denominator is zero/negative or incomplete. |
| Rounding | Round only the final aggregate or round each line before aggregation. | Round each monetary line extension to cents `HALF_UP` before summing; make Procurement's pipeline contract and boundary tests explicit before consumers rely on it. |
| Source gaps / zero values | Show partial values as complete; show zero; or mark incomplete. | Show true zero only when all required sources confirm no eligible events. Mark unavailable/incomplete sources visibly; never substitute zero or infer legacy receipt value. |
| Reversal handling | Trust Payables `POSTED` status or reconcile with Accounting journal reversals. | Require a source-linked Accounting reconciliation state before presenting the total as ledger-reconciled; otherwise label it as Payables document spend and disclose the limitation. |

## Status

This proposal adds no implementation, tests, migration, API signature, currency conversion or accepted accounting policy. It was checked against public API contracts at `84bab032ccff4790421b5a55e0ebdebff38209e5`; application tests are not applicable and were not run. The proposed slices and numerical examples are design material only.
