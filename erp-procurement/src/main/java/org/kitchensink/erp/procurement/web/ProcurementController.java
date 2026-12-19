// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.web;

import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.crm.api.CrmAccount;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.procurement.api.ProcurementRequestLine;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrderLineRequest;
import org.kitchensink.erp.procurement.api.PurchaseReceiptLineRequest;
import org.kitchensink.erp.procurement.api.SupplierOfferLine;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Provides local supplier, sourcing, purchasing, receiving and performance screens. */
@Controller
public class ProcurementController {
    private final ProcurementService procurement;
    private final PlatformService platform;
    private final CrmService crm;
    private final CatalogService catalog;

    /** Creates procurement routes with public contracts only. */
    public ProcurementController(ProcurementService procurement, PlatformService platform,
                                 CrmService crm, CatalogService catalog) {
        this.procurement = procurement;
        this.platform = platform;
        this.crm = crm;
        this.catalog = catalog;
    }

    /** Shows entity-scoped supplier, requisition, RFQ, order, receipt and return lists. */
    @GetMapping("/procurement")
    public String home(@RequestParam(defaultValue = "") String text,
                       @RequestParam(defaultValue = "") String requisitionStatus,
                       @RequestParam(defaultValue = "") String rfqStatus,
                       @RequestParam(defaultValue = "") String orderStatus,
                       @RequestParam(defaultValue = "0") int page,
                       @RequestParam(required = false) Long ratingSupplierId,
                       HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            int size = platform.entityPageSize(actor, entityId);
            model.addAttribute("actor", actor);
            model.addAttribute("entityId", entityId);
            model.addAttribute("text", text);
            model.addAttribute("requisitionStatus", requisitionStatus);
            model.addAttribute("rfqStatus", rfqStatus);
            model.addAttribute("orderStatus", orderStatus);
            model.addAttribute("page", page);
            model.addAttribute("selectedEntity", platform.legalEntity(actor, entityId));
            var suppliers = supplierAccounts(actor, entityId);
            model.addAttribute("suppliers", suppliers);
            model.addAttribute("blockedSupplierIds", suppliers.stream()
                    .filter(account -> procurement.supplierBlocked(actor, entityId, account.id()))
                    .map(account -> account.id()).toList());
            model.addAttribute("skus", catalog.searchSkus(actor, entityId, "", null, null,
                    CatalogLifecycle.ACTIVE, null, 0, 100).entries());
            model.addAttribute("contracts", procurement.searchSupplierContracts(actor, entityId, text, "", page, size));
            model.addAttribute("supplierCatalog", procurement.searchSupplierCatalog(actor, entityId,
                    text, null, page, size));
            model.addAttribute("requisitions", procurement.searchRequisitions(actor, entityId, text,
                    requisitionStatus, page, size));
            model.addAttribute("rfqs", procurement.searchRequestsForQuote(actor, entityId, text,
                    rfqStatus, page, size));
            model.addAttribute("orders", procurement.searchPurchaseOrders(actor, entityId, text,
                    orderStatus, page, size));
            model.addAttribute("receipts", procurement.searchReceipts(actor, entityId, text, page, size));
            model.addAttribute("returns", procurement.searchSupplierReturns(actor, entityId, text, page, size));
            model.addAttribute("ratingSupplierId", ratingSupplierId);
            if (ratingSupplierId != null) {
                try {
                    model.addAttribute("rating", procurement.supplierRating(actor, entityId, ratingSupplierId));
                } catch (IllegalArgumentException ex) {
                    model.addAttribute("ratingError", ex.getMessage());
                }
            }
            return "procurement/index";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    private List<CrmAccount> supplierAccounts(Actor actor, long entityId) {
        List<CrmAccount> suppliers = new ArrayList<>();
        int crmPage = 0;
        boolean hasNext;
        do {
            var accountPage = crm.searchAccounts(actor, entityId, "", crmPage++, 100);
            accountPage.entries().stream()
                    .filter(account -> account.supplierIdentifier() != null && account.mergedIntoAccountId() == null)
                    .forEach(suppliers::add);
            hasNext = accountPage.hasNext();
        } while (hasNext);
        return List.copyOf(suppliers);
    }

    /** Reads one requisition and its immutable lifecycle history. */
    @GetMapping("/procurement/requisitions/{id}")
    public String requisition(@PathVariable long id, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            model.addAttribute("actor", actor);
            model.addAttribute("requisition", procurement.requisition(actor, entityId, id));
            model.addAttribute("history", procurement.history(actor, entityId, "REQUISITION", id));
            return "procurement/requisition";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Reads one RFQ, its competing bids and lifecycle history. */
    @GetMapping("/procurement/rfqs/{id}")
    public String rfq(@PathVariable long id, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            var rfq = procurement.requestForQuote(actor, entityId, id);
            model.addAttribute("actor", actor);
            model.addAttribute("rfq", rfq);
            model.addAttribute("bids", procurement.bids(actor, entityId, id));
            model.addAttribute("history", procurement.history(actor, entityId, "RFQ", id));
            return "procurement/rfq";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Reads one purchase order and its immutable lifecycle history. */
    @GetMapping("/procurement/orders/{id}")
    public String order(@PathVariable long id, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            model.addAttribute("actor", actor);
            model.addAttribute("order", procurement.purchaseOrder(actor, entityId, id));
            model.addAttribute("amendments", procurement.purchaseOrderAmendments(actor, entityId, id));
            model.addAttribute("history", procurement.history(actor, entityId, "ORDER", id));
            return "procurement/order";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Reads one receipt and its captured line details. */
    @GetMapping("/procurement/receipts/{id}")
    public String receipt(@PathVariable long id, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            model.addAttribute("actor", actor);
            model.addAttribute("receipt", procurement.receipt(actor, entityId, id));
            return "procurement/receipt";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Updates the entity purchase approval limit and receipt tolerance. */
    @PostMapping("/procurement/settings")
    public String configure(@RequestParam BigDecimal approvalLimit,
                            @RequestParam BigDecimal overReceiptPercent,
                            HttpSession session, RedirectAttributes redirect) {
        return update(() -> procurement.configure(actor(session), entityId(session), approvalLimit, overReceiptPercent),
                "Procurement policy saved.", redirect);
    }

    /** Blocks or unblocks a supplier for new sourcing commitments. */
    @PostMapping("/procurement/suppliers/{id}/block")
    public String supplierBlock(@PathVariable long id, @RequestParam boolean blocked,
                                @RequestParam String reason, HttpSession session,
                                RedirectAttributes redirect) {
        return update(() -> procurement.setSupplierBlocked(actor(session), entityId(session), id, blocked, reason),
                blocked ? "Supplier blocked from new procurement commitments."
                        : "Supplier unblocked for new procurement commitments.", redirect);
    }

    /** Creates a supplier contract draft. */
    @PostMapping("/procurement/contracts")
    public String createContract(@RequestParam long supplierId, @RequestParam String reference,
                                 @RequestParam String currency, @RequestParam LocalDate startsOn,
                                 @RequestParam LocalDate endsOn, HttpSession session, RedirectAttributes redirect) {
        return update(() -> procurement.createSupplierContract(actor(session), entityId(session), supplierId,
                reference, currency, startsOn, endsOn), "Supplier contract draft created.", redirect);
    }

    /** Changes a supplier contract lifecycle. */
    @PostMapping("/procurement/contracts/{id}/status")
    public String contractStatus(@PathVariable long id, @RequestParam String status,
                                 HttpSession session, RedirectAttributes redirect) {
        return update(() -> procurement.changeSupplierContractStatus(actor(session), entityId(session), id, status),
                "Supplier contract status updated.", redirect);
    }

    /** Saves a supplier-specific item price and lead-time snapshot. */
    @PostMapping("/procurement/supplier-catalog")
    public String supplierCatalog(@RequestParam long supplierId, @RequestParam long skuId,
                                  @RequestParam String supplierItemCode, @RequestParam String unitCode,
                                  @RequestParam BigDecimal unitPrice, @RequestParam String currency,
                                  @RequestParam int leadDays, HttpSession session, RedirectAttributes redirect) {
        return update(() -> procurement.setSupplierCatalogItem(actor(session), entityId(session), supplierId, skuId,
                supplierItemCode, unitCode, unitPrice, currency, leadDays), "Supplier catalog item saved.", redirect);
    }

    /** Creates one-line requisition draft with a live Catalog SKU snapshot. */
    @PostMapping("/procurement/requisitions")
    public String createRequisition(@RequestParam String reference, @RequestParam LocalDate requiredBy,
                                    @RequestParam String currency, @RequestParam long skuId,
                                    @RequestParam BigDecimal quantity, @RequestParam String unitCode,
                                    @RequestParam BigDecimal estimatedUnitPrice,
                                    HttpSession session, RedirectAttributes redirect) {
        return update(() -> procurement.createRequisition(actor(session), entityId(session), reference, requiredBy,
                currency, List.of(new ProcurementRequestLine(skuId, quantity, unitCode, estimatedUnitPrice))),
                "Requisition draft created.", redirect);
    }

    /** Submits a requisition for approval. */
    @PostMapping("/procurement/requisitions/{id}/submit")
    public String submitRequisition(@PathVariable long id, HttpSession session, RedirectAttributes redirect) {
        return update(() -> procurement.submitRequisition(actor(session), entityId(session), id),
                "Requisition submitted.", redirect);
    }

    /** Approves or rejects a submitted requisition. */
    @PostMapping("/procurement/requisitions/{id}/decision")
    public String requisitionDecision(@PathVariable long id, @RequestParam String decision,
                                      @RequestParam String note, HttpSession session, RedirectAttributes redirect) {
        return update(() -> {
            if ("APPROVE".equals(decision)) {
                procurement.approveRequisition(actor(session), entityId(session), id, note);
            } else {
                procurement.rejectRequisition(actor(session), entityId(session), id, note);
            }
        }, "Requisition decision recorded.", redirect);
    }

    /** Cancels an unapproved requisition. */
    @PostMapping("/procurement/requisitions/{id}/cancel")
    public String cancelRequisition(@PathVariable long id, @RequestParam String reason,
                                    HttpSession session, RedirectAttributes redirect) {
        return update(() -> procurement.cancelRequisition(actor(session), entityId(session), id, reason),
                "Requisition cancelled.", redirect);
    }

    /** Creates an RFQ for an approved requisition and comma-separated supplier IDs. */
    @PostMapping("/procurement/rfqs")
    public String createRfq(@RequestParam String reference, @RequestParam long requisitionId,
                            @RequestParam LocalDate closesOn, @RequestParam String supplierIds,
                            HttpSession session, RedirectAttributes redirect) {
        return update(() -> procurement.createRequestForQuote(actor(session), entityId(session), reference,
                requisitionId, closesOn, parseIds(supplierIds)), "RFQ draft created.", redirect);
    }

    /** Opens the RFQ for invited suppliers' local bid entry. */
    @PostMapping("/procurement/rfqs/{id}/open")
    public String openRfq(@PathVariable long id, HttpSession session, RedirectAttributes redirect) {
        return update(() -> procurement.openRequestForQuote(actor(session), entityId(session), id),
                "RFQ opened.", redirect);
    }

    /** Closes an unawarded RFQ and resolves its submitted bids as not selected. */
    @PostMapping("/procurement/rfqs/{id}/close")
    public String closeRfq(@PathVariable long id, @RequestParam String reason,
                           HttpSession session, RedirectAttributes redirect) {
        return update(() -> procurement.closeRequestForQuote(actor(session), entityId(session), id, reason),
                "RFQ closed.", redirect);
    }

    /** Records a bid with one quoted unit price per displayed RFQ line. */
    @PostMapping("/procurement/rfqs/{id}/bids")
    public String submitBid(@PathVariable long id, @RequestParam long supplierId, @RequestParam String currency,
                            @RequestParam LocalDate validThrough, @RequestParam String unitPrices,
                            HttpSession session, RedirectAttributes redirect) {
        return update(() -> {
            var rfq = procurement.requestForQuote(actor(session), entityId(session), id);
            List<BigDecimal> prices = parsePrices(unitPrices);
            if (prices.size() != rfq.lines().size()) {
                throw new IllegalArgumentException("Enter one unit price for each RFQ line in displayed order.");
            }
            List<SupplierOfferLine> offers = java.util.stream.IntStream.range(0, prices.size())
                    .mapToObj(index -> {
                        var line = rfq.lines().get(index);
                        return new SupplierOfferLine(line.skuId(), line.quantity(), line.unitCode(), prices.get(index));
                    }).toList();
            procurement.submitBid(actor(session), entityId(session), id, supplierId, currency, validThrough, offers);
        }, "Supplier bid recorded.", redirect);
    }

    /** Withdraws one submitted bid while its RFQ is open. */
    @PostMapping("/procurement/rfqs/{id}/bids/{bidId}/withdraw")
    public String withdrawBid(@PathVariable long id, @PathVariable long bidId, @RequestParam String reason,
                              HttpSession session, RedirectAttributes redirect) {
        return update(() -> procurement.withdrawBid(actor(session), entityId(session), id, bidId, reason),
                "Supplier bid withdrawn.", redirect);
    }

    /** Selects a competing bid with a persisted rationale. */
    @PostMapping("/procurement/rfqs/{id}/award")
    public String award(@PathVariable long id, @RequestParam long bidId, @RequestParam String rationale,
                        HttpSession session, RedirectAttributes redirect) {
        return update(() -> procurement.selectBid(actor(session), entityId(session), id, bidId, rationale),
                "Sourcing decision recorded.", redirect);
    }

    /** Creates a direct one-line purchase-order draft. */
    @PostMapping("/procurement/orders")
    public String createOrder(@RequestParam String reference, @RequestParam long supplierId,
                              @RequestParam String currency, @RequestParam LocalDate orderDate,
                              @RequestParam long skuId, @RequestParam BigDecimal quantity,
                              @RequestParam String unitCode, @RequestParam BigDecimal unitPrice,
                              @RequestParam String description, HttpSession session, RedirectAttributes redirect) {
        return update(() -> procurement.createPurchaseOrder(actor(session), entityId(session), reference, supplierId,
                currency, orderDate, List.of(new PurchaseOrderLineRequest(skuId, quantity, unitCode,
                        unitPrice, description))), "Purchase order draft created.", redirect);
    }

    /** Creates a purchase order from the selected RFQ award. */
    @PostMapping("/procurement/rfqs/{id}/orders")
    public String createOrderFromAward(@PathVariable long id, @RequestParam String reference,
                                       @RequestParam LocalDate orderDate,
                                       HttpSession session, RedirectAttributes redirect) {
        return update(() -> procurement.createPurchaseOrderFromAward(actor(session), entityId(session), id,
                reference, orderDate), "Purchase order draft created from award.", redirect);
    }

    /** Submits a purchase order for amount-limit approval. */
    @PostMapping("/procurement/orders/{id}/submit")
    public String submitOrder(@PathVariable long id, HttpSession session, RedirectAttributes redirect) {
        return update(() -> procurement.submitPurchaseOrder(actor(session), entityId(session), id),
                "Purchase order submitted.", redirect);
    }

    /** Approves or rejects a submitted purchase order. */
    @PostMapping("/procurement/orders/{id}/decision")
    public String orderDecision(@PathVariable long id, @RequestParam String decision, @RequestParam String note,
                                HttpSession session, RedirectAttributes redirect) {
        return update(() -> {
            if ("APPROVE".equals(decision)) {
                procurement.approvePurchaseOrder(actor(session), entityId(session), id, note);
            } else {
                procurement.rejectPurchaseOrder(actor(session), entityId(session), id, note);
            }
        }, "Purchase-order decision recorded.", redirect);
    }

    /** Captures supplier order acknowledgment. */
    @PostMapping("/procurement/orders/{id}/acknowledge")
    public String acknowledgeOrder(@PathVariable long id, @RequestParam String supplierReference,
                                   @RequestParam LocalDate acknowledgedOn,
                                   HttpSession session, RedirectAttributes redirect) {
        return update(() -> procurement.acknowledgePurchaseOrder(actor(session), entityId(session), id,
                supplierReference, acknowledgedOn), "Supplier acknowledgment recorded.", redirect);
    }

    /** Amends an open order line while preserving the previous snapshot. */
    @PostMapping("/procurement/orders/{id}/amend")
    public String amendOrder(@PathVariable long id, @RequestParam int lineNumber,
                             @RequestParam BigDecimal quantity, @RequestParam BigDecimal unitPrice,
                             @RequestParam String reason, HttpSession session, RedirectAttributes redirect) {
        return update(() -> procurement.amendPurchaseOrderLine(actor(session), entityId(session), id,
                lineNumber, quantity, unitPrice, reason), "Purchase-order amendment recorded.", redirect);
    }

    /** Cancels unreceived quantities on an open order. */
    @PostMapping("/procurement/orders/{id}/cancel-open")
    public String cancelOpen(@PathVariable long id, @RequestParam String reason,
                             HttpSession session, RedirectAttributes redirect) {
        return update(() -> procurement.cancelPurchaseOrderOpenQuantity(actor(session), entityId(session), id, reason),
                "Open purchase-order quantities cancelled.", redirect);
    }

    /** Records a partial supplier receipt with an idempotency key and one line. */
    @PostMapping("/procurement/orders/{id}/receipts")
    public String receipt(@PathVariable long id, @RequestParam String sourceKey, @RequestParam String reference,
                          @RequestParam LocalDate receivedOn, @RequestParam int orderLineNumber,
                          @RequestParam BigDecimal quantity, @RequestParam String unitCode,
                          @RequestParam(defaultValue = "") String lotCode,
                          @RequestParam(defaultValue = "") String supplierSerial,
                          HttpSession session, RedirectAttributes redirect) {
        return update(() -> procurement.recordReceipt(actor(session), entityId(session), id, sourceKey, reference,
                receivedOn, List.of(new PurchaseReceiptLineRequest(orderLineNumber, quantity, unitCode,
                        lotCode, supplierSerial))), "Supplier receipt recorded; inventory posting awaits Workflow integration.",
                redirect);
    }

    /** Records a bounded return against one recorded supplier receipt line. */
    @PostMapping("/procurement/receipts/{id}/returns")
    public String returnToSupplier(@PathVariable long id, @RequestParam int lineNumber,
                                   @RequestParam String reference, @RequestParam BigDecimal quantity,
                                   @RequestParam LocalDate returnedOn, @RequestParam String reason,
                                   HttpSession session, RedirectAttributes redirect) {
        return update(() -> procurement.returnToSupplier(actor(session), entityId(session), id, lineNumber,
                reference, quantity, returnedOn, reason),
                "Vendor return recorded; inventory reversal awaits Workflow integration.", redirect);
    }

    /** Reverses a recorded vendor-return entry without writing Inventory or journal effects. */
    @PostMapping("/procurement/returns/{id}/reverse")
    public String reverseSupplierReturn(@PathVariable long id, @RequestParam String reference,
                                        @RequestParam LocalDate reversedOn, @RequestParam String reason,
                                        HttpSession session, RedirectAttributes redirect) {
        return update(() -> procurement.reverseSupplierReturn(actor(session), entityId(session), id,
                reference, reversedOn, reason),
                "Vendor return record reversed; physical and journal effects remain with Workflow.", redirect);
    }

    /** Captures a landed-cost estimate for one order line. */
    @PostMapping("/procurement/orders/{id}/landed-cost")
    public String landedCost(@PathVariable long id, @RequestParam int lineNumber,
                             @RequestParam BigDecimal amount, @RequestParam String basis,
                             HttpSession session, RedirectAttributes redirect) {
        return update(() -> procurement.setLandedCostEstimate(actor(session), entityId(session), id,
                lineNumber, amount, basis), "Landed-cost estimate saved.", redirect);
    }

    /** Records a supplier rating from delivery, quality and service dimensions. */
    @PostMapping("/procurement/supplier-ratings")
    public String rateSupplier(@RequestParam long supplierId, @RequestParam LocalDate ratedOn,
                               @RequestParam int deliveryScore, @RequestParam int qualityScore,
                               @RequestParam int serviceScore, @RequestParam String note,
                               HttpSession session, RedirectAttributes redirect) {
        return update(() -> procurement.rateSupplier(actor(session), entityId(session), supplierId, ratedOn,
                deliveryScore, qualityScore, serviceScore, note), "Supplier performance rating recorded.", redirect);
    }

    private String update(Runnable operation, String message, RedirectAttributes redirect) {
        try {
            operation.run();
            redirect.addFlashAttribute("message", message);
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/procurement";
    }

    private Actor actor(HttpSession session) {
        Object selected = session.getAttribute("persona");
        return platform.localActor(selected instanceof String value ? value : "viewer");
    }

    private static long entityId(HttpSession session) {
        Object value = session.getAttribute("entityId");
        return value instanceof Number number ? number.longValue() : 1L;
    }

    private static List<Long> parseIds(String values) {
        if (values == null || values.isBlank()) {
            return List.of();
        }
        try {
            return Arrays.stream(values.split("\\s*,\\s*")).map(Long::valueOf).toList();
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Supplier IDs must be comma-separated numbers.", ex);
        }
    }

    private static List<BigDecimal> parsePrices(String values) {
        if (values == null || values.isBlank()) {
            return List.of();
        }
        try {
            return Arrays.stream(values.split("\\s*,\\s*")).map(BigDecimal::new).toList();
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Bid unit prices must be comma-separated decimal amounts.", ex);
        }
    }
}
