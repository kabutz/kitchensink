// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.web;

import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.inventory.api.InventoryDocumentType;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Provides local warehouse, stock, receiving, transfer, reservation and count workflows. */
@Controller
public class InventoryController {
    private static final DateTimeFormatter HISTORY_TIME_FORMAT = DateTimeFormatter.ISO_ZONED_DATE_TIME;

    private final InventoryService inventory;
    private final PlatformService platform;
    private final CatalogService catalog;

    /** Creates the inventory operator routes. */
    public InventoryController(InventoryService inventory, PlatformService platform, CatalogService catalog) {
        this.inventory = inventory;
        this.platform = platform;
        this.catalog = catalog;
    }

    /**
     * Shows entity-scoped warehouse balances and independently paged Catalog choices.
     * Optional return-source fields select an existing issued line without changing stock.
     */
    @GetMapping("/inventory")
    public String home(@RequestParam(defaultValue = "") String text,
                       @RequestParam(required = false) Long warehouseId,
                       @RequestParam(required = false) Long binId,
                       @RequestParam(defaultValue = "0") int page,
                       @RequestParam(defaultValue = "") String documentText,
                       @RequestParam(defaultValue = "") String receiptStatus,
                       @RequestParam(defaultValue = "") String transferStatus,
                       @RequestParam(defaultValue = "") String countStatus,
                       @RequestParam(defaultValue = "0") int receiptPage,
                       @RequestParam(defaultValue = "0") int transferPage,
                       @RequestParam(defaultValue = "0") int countPage,
                       @RequestParam(defaultValue = "") String skuText,
                       @RequestParam(defaultValue = "0") int skuPage,
                       @RequestParam(required = false) Long returnMovementId,
                       @RequestParam(required = false) Integer returnLineNumber,
                       HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            model.addAttribute("actor", actor);
            model.addAttribute("entityId", entityId);
            model.addAttribute("text", text);
            model.addAttribute("warehouseId", warehouseId);
            model.addAttribute("binId", binId);
            model.addAttribute("page", page);
            model.addAttribute("documentText", documentText);
            model.addAttribute("receiptStatus", receiptStatus);
            model.addAttribute("transferStatus", transferStatus);
            model.addAttribute("countStatus", countStatus);
            model.addAttribute("receiptPage", receiptPage);
            model.addAttribute("transferPage", transferPage);
            model.addAttribute("countPage", countPage);
            model.addAttribute("warehouses", inventory.warehouses(actor, entityId));
            model.addAttribute("bins", inventory.bins(actor, entityId));
            model.addAttribute("locations", platform.locations(actor, entityId));
            var skuChoices = catalog.searchSkus(actor, entityId, skuText, null, null,
                    CatalogLifecycle.ACTIVE, null, skuPage, 100);
            model.addAttribute("skuText", skuText);
            model.addAttribute("skuPage", skuPage);
            model.addAttribute("skuChoices", skuChoices);
            model.addAttribute("skus", skuChoices.entries());
            if (returnMovementId != null || returnLineNumber != null) {
                if (returnMovementId == null || returnLineNumber == null) {
                    throw new IllegalArgumentException("Select both an issue movement and its line number.");
                }
                var source = inventory.movement(actor, entityId, returnMovementId);
                if ((!"ISSUE".equals(source.sourceType()) && !"RESERVATION".equals(source.sourceType()))
                        || source.lines().stream().noneMatch(line -> line.lineNumber() == returnLineNumber)) {
                    throw new IllegalArgumentException("Select a line from an issued stock movement.");
                }
                model.addAttribute("returnSource", source);
                model.addAttribute("returnMovementId", returnMovementId);
                model.addAttribute("returnLineNumber", returnLineNumber);
            }
            model.addAttribute("stock", inventory.searchStock(actor, entityId, text, warehouseId,
                    binId, page, 20));
            model.addAttribute("lots", inventory.searchLots(actor, entityId, "", 0, 10).entries());
            model.addAttribute("serials", inventory.searchSerials(actor, entityId, "", 0, 10).entries());
            model.addAttribute("reservations",
                    inventory.searchReservations(actor, entityId, "", "ACTIVE", 0, 10).entries());
            model.addAttribute("receipts",
                    inventory.searchReceipts(actor, entityId, documentText, receiptStatus, receiptPage, 10));
            model.addAttribute("transfers",
                    inventory.searchTransfers(actor, entityId, documentText, transferStatus, transferPage, 10));
            model.addAttribute("counts",
                    inventory.searchCounts(actor, entityId, documentText, countStatus, countPage, 10));
            model.addAttribute("valuation", inventory.valuation(actor, entityId, warehouseId));
            return "inventory/index";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Creates a warehouse optionally anchored to an active Platform location. */
    @PostMapping("/inventory/warehouses")
    public String createWarehouse(@RequestParam String code, @RequestParam String name,
                                  @RequestParam(required = false) Long platformLocationId,
                                  HttpSession session, RedirectAttributes redirect) {
        return update(() -> inventory.createWarehouse(actor(session), entityId(session), code, name, platformLocationId),
                "Warehouse created.", redirect, "/inventory");
    }

    /** Activates or deactivates an entity-owned warehouse. */
    @PostMapping("/inventory/warehouses/{id}/active")
    public String setWarehouseActive(@PathVariable long id, @RequestParam boolean active,
                                     HttpSession session, RedirectAttributes redirect) {
        return update(() -> inventory.setWarehouseActive(actor(session), entityId(session), id, active),
                "Warehouse availability updated.", redirect, "/inventory");
    }

    /** Creates a storage bin in an active warehouse. */
    @PostMapping("/inventory/bins")
    public String createBin(@RequestParam long warehouseId, @RequestParam String code,
                            @RequestParam String name, HttpSession session, RedirectAttributes redirect) {
        return update(() -> inventory.createBin(actor(session), entityId(session), warehouseId, code, name),
                "Bin created.", redirect, "/inventory");
    }

    /** Activates or deactivates an entity-owned storage bin. */
    @PostMapping("/inventory/bins/{id}/active")
    public String setBinActive(@PathVariable long id, @RequestParam boolean active,
                               HttpSession session, RedirectAttributes redirect) {
        return update(() -> inventory.setBinActive(actor(session), entityId(session), id, active),
                "Bin availability updated.", redirect, "/inventory");
    }

    /** Shows a receipt draft or its posted lifecycle. */
    @GetMapping("/inventory/receipts/{id}")
    public String receipt(@PathVariable long id, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            model.addAttribute("receipt", inventory.receipt(actor, entityId, id));
            model.addAttribute("history", inventory.documentHistory(actor, entityId,
                    InventoryDocumentType.RECEIPT, id));
            model.addAttribute("entityZone", ZoneId.of(platform.entityTimeZone(actor, entityId)));
            model.addAttribute("historyTimeFormatter", HISTORY_TIME_FORMAT);
            return "inventory/receipt";
        } catch (IllegalArgumentException ex) {
            throw notFoundOrBadRequest(ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Creates a draft receipt containing one item line. */
    @PostMapping("/inventory/receipts")
    public String createReceipt(@RequestParam String reference, @RequestParam long binId,
                                @RequestParam LocalDate date, @RequestParam String description,
                                @RequestParam long skuId, @RequestParam BigDecimal quantity,
                                @RequestParam String unitCode, @RequestParam BigDecimal unitCost,
                                @RequestParam(required = false) String lotCode,
                                @RequestParam(required = false) LocalDate expiresOn,
                                @RequestParam(required = false) String serialNumbers,
                                @RequestParam(defaultValue = "") String memo,
                                HttpSession session, RedirectAttributes redirect) {
        return create(() -> inventory.createReceipt(actor(session), entityId(session), reference, binId,
                date, description, List.of(item(skuId, quantity, unitCode, unitCost, lotCode, expiresOn,
                        serialNumbers, memo))), "Receipt draft created.", redirect, "/inventory/receipts/");
    }

    /** Posts an inventory receipt draft. */
    @PostMapping("/inventory/receipts/{id}/post")
    public String postReceipt(@PathVariable long id, HttpSession session, RedirectAttributes redirect) {
        return update(() -> inventory.postReceipt(actor(session), entityId(session), id),
                "Receipt posted; stock and FIFO valuation updated.", redirect, "/inventory/receipts/" + id);
    }

    /** Cancels an unposted receipt. */
    @PostMapping("/inventory/receipts/{id}/cancel")
    public String cancelReceipt(@PathVariable long id, @RequestParam String reason,
                                HttpSession session, RedirectAttributes redirect) {
        return update(() -> inventory.cancelReceipt(actor(session), entityId(session), id, reason),
                "Receipt draft cancelled.", redirect, "/inventory/receipts/" + id);
    }

    /** Posts one stock issue by FIFO. */
    @PostMapping("/inventory/issues")
    public String issue(@RequestParam String reference, @RequestParam long binId,
                        @RequestParam LocalDate date, @RequestParam String description,
                        @RequestParam long skuId, @RequestParam BigDecimal quantity,
                        @RequestParam String unitCode, @RequestParam(required = false) String lotCode,
                        @RequestParam(required = false) String serialNumbers,
                        @RequestParam(defaultValue = "") String memo,
                        HttpSession session, RedirectAttributes redirect) {
        return update(() -> inventory.issue(actor(session), entityId(session), reference, binId, date,
                description, List.of(item(skuId, quantity, unitCode, BigDecimal.ZERO, lotCode, null,
                        serialNumbers, memo))), "Stock issue posted.", redirect, "/inventory");
    }

    /** Reserves eligible stock for an order or other local demand reference. */
    @PostMapping("/inventory/reservations")
    public String reserve(@RequestParam String reference, @RequestParam long skuId,
                          @RequestParam BigDecimal quantity, @RequestParam String unitCode,
                          @RequestParam LocalDate date, @RequestParam(required = false) String lotCode,
                          @RequestParam(required = false) String serialCode,
                          HttpSession session, RedirectAttributes redirect) {
        return create(() -> inventory.reserve(actor(session), entityId(session), reference, skuId,
                quantity, unitCode, date, lotCode, serialCode), "Stock reserved.", redirect,
                "/inventory/reservations/");
    }

    /** Searches all reservation states using the existing entity-scoped read and page bounds. */
    @GetMapping("/inventory/reservations")
    public String reservations(@RequestParam(defaultValue = "") String text,
                               @RequestParam(defaultValue = "") String status,
                               @RequestParam(defaultValue = "0") int page,
                               HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            model.addAttribute("reservations", inventory.searchReservations(actor, entityId(session), text, status, page, 10));
            model.addAttribute("actor", actor);
            model.addAttribute("text", text);
            model.addAttribute("status", status.toUpperCase(Locale.ROOT));
            model.addAttribute("page", page);
            return "inventory/reservations";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Shows a reservation and its protected batch/bin allocations. */
    @GetMapping("/inventory/reservations/{id}")
    public String reservation(@PathVariable long id, HttpSession session, Model model) {
        try {
            model.addAttribute("reservation", inventory.reservation(actor(session), entityId(session), id));
            return "inventory/reservation";
        } catch (IllegalArgumentException ex) {
            throw notFoundOrBadRequest(ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Releases an active reservation. */
    @PostMapping("/inventory/reservations/{id}/release")
    public String releaseReservation(@PathVariable long id, @RequestParam String reason,
                                     HttpSession session, RedirectAttributes redirect) {
        return update(() -> inventory.releaseReservation(actor(session), entityId(session), id, reason),
                "Reservation released.", redirect, "/inventory");
    }

    /** Issues stock from an active reservation. */
    @PostMapping("/inventory/reservations/{id}/fulfill")
    public String fulfillReservation(@PathVariable long id, HttpSession session, RedirectAttributes redirect) {
        return update(() -> inventory.fulfillReservation(actor(session), entityId(session), id),
                "Reservation fulfilled as an issue.", redirect, "/inventory");
    }

    /** Shows one transfer, including dispatched in-transit status. */
    @GetMapping("/inventory/transfers/{id}")
    public String transfer(@PathVariable long id, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            model.addAttribute("transfer", inventory.transfer(actor, entityId, id));
            model.addAttribute("history", inventory.documentHistory(actor, entityId,
                    InventoryDocumentType.TRANSFER, id));
            model.addAttribute("entityZone", ZoneId.of(platform.entityTimeZone(actor, entityId)));
            model.addAttribute("historyTimeFormatter", HISTORY_TIME_FORMAT);
            return "inventory/transfer";
        } catch (IllegalArgumentException ex) {
            throw notFoundOrBadRequest(ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Creates a draft transfer containing one item line. */
    @PostMapping("/inventory/transfers")
    public String createTransfer(@RequestParam String reference, @RequestParam long sourceBinId,
                                 @RequestParam long destinationBinId, @RequestParam LocalDate date,
                                 @RequestParam String description, @RequestParam long skuId,
                                 @RequestParam BigDecimal quantity, @RequestParam String unitCode,
                                 @RequestParam(required = false) String lotCode,
                                 @RequestParam(required = false) String serialNumbers,
                                 HttpSession session, RedirectAttributes redirect) {
        return create(() -> inventory.createTransfer(actor(session), entityId(session), reference,
                sourceBinId, destinationBinId, date, description, List.of(item(skuId, quantity,
                        unitCode, BigDecimal.ZERO, lotCode, null, serialNumbers, "Transfer"))),
                "Transfer draft created.", redirect, "/inventory/transfers/");
    }

    /** Dispatches a draft transfer from its source bin. */
    @PostMapping("/inventory/transfers/{id}/dispatch")
    public String dispatchTransfer(@PathVariable long id, HttpSession session, RedirectAttributes redirect) {
        return update(() -> inventory.dispatchTransfer(actor(session), entityId(session), id),
                "Transfer dispatched; stock is in transit.", redirect, "/inventory/transfers/" + id);
    }

    /** Receives dispatched stock at its destination. */
    @PostMapping("/inventory/transfers/{id}/receive")
    public String receiveTransfer(@PathVariable long id, HttpSession session, RedirectAttributes redirect) {
        return update(() -> inventory.receiveTransfer(actor(session), entityId(session), id),
                "Transfer received into destination stock.", redirect, "/inventory/transfers/" + id);
    }

    /** Confirms physical return of dispatched goods to their original source, without journals. */
    @PostMapping("/inventory/transfers/{id}/reverse")
    public String reverseTransfer(@PathVariable long id, @RequestParam LocalDate returnedOn,
                                  @RequestParam String reason, HttpSession session, RedirectAttributes redirect) {
        return update(() -> inventory.reverseDispatchedTransfer(actor(session), entityId(session), id,
                        returnedOn, reason),
                "Dispatched stock returned to source; accounting remains pending.", redirect,
                "/inventory/transfers/" + id);
    }

    /** Cancels a transfer before dispatch. */
    @PostMapping("/inventory/transfers/{id}/cancel")
    public String cancelTransfer(@PathVariable long id, @RequestParam String reason,
                                 HttpSession session, RedirectAttributes redirect) {
        return update(() -> inventory.cancelTransfer(actor(session), entityId(session), id, reason),
                "Transfer draft cancelled.", redirect, "/inventory/transfers/" + id);
    }

    /** Opens a snapshot count sheet for a bin. */
    @PostMapping("/inventory/counts")
    public String createCount(@RequestParam String reference, @RequestParam long binId,
                              @RequestParam LocalDate date, HttpSession session,
                              RedirectAttributes redirect) {
        return create(() -> inventory.createCount(actor(session), entityId(session), reference, binId, date),
                "Count sheet opened from current stock.", redirect, "/inventory/counts/");
    }

    /** Shows a count snapshot and collected quantities. */
    @GetMapping("/inventory/counts/{id}")
    public String count(@PathVariable long id, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            model.addAttribute("count", inventory.count(actor, entityId, id));
            model.addAttribute("history", inventory.documentHistory(actor, entityId,
                    InventoryDocumentType.COUNT, id));
            model.addAttribute("entityZone", ZoneId.of(platform.entityTimeZone(actor, entityId)));
            model.addAttribute("historyTimeFormatter", HISTORY_TIME_FORMAT);
            return "inventory/count";
        } catch (IllegalArgumentException ex) {
            throw notFoundOrBadRequest(ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Records a counted quantity for a captured SKU/batch line. */
    @PostMapping("/inventory/counts/{id}/lines")
    public String recordCount(@PathVariable long id, @RequestParam long skuId,
                              @RequestParam String batchCode, @RequestParam BigDecimal countedQuantity,
                              HttpSession session, RedirectAttributes redirect) {
        return update(() -> inventory.recordCount(actor(session), entityId(session), id,
                skuId, batchCode, countedQuantity), "Counted quantity saved.", redirect, "/inventory/counts/" + id);
    }

    /** Posts recorded cycle-count variances as stock movements. */
    @PostMapping("/inventory/counts/{id}/post")
    public String postCount(@PathVariable long id, HttpSession session, RedirectAttributes redirect) {
        return update(() -> inventory.postCount(actor(session), entityId(session), id),
                "Count posted; variances are recorded.", redirect, "/inventory/counts/" + id);
    }

    /** Cancels an unposted count. */
    @PostMapping("/inventory/counts/{id}/cancel")
    public String cancelCount(@PathVariable long id, @RequestParam String reason,
                              HttpSession session, RedirectAttributes redirect) {
        return update(() -> inventory.cancelCount(actor(session), entityId(session), id, reason),
                "Count sheet cancelled.", redirect, "/inventory/counts/" + id);
    }

    /** Posts a positive or negative stock adjustment. */
    @PostMapping("/inventory/adjustments")
    public String adjust(@RequestParam String reference, @RequestParam long binId,
                         @RequestParam long skuId, @RequestParam BigDecimal signedQuantity,
                         @RequestParam String unitCode, @RequestParam(required = false) BigDecimal unitCost,
                         @RequestParam LocalDate date, @RequestParam(required = false) String lotCode,
                         @RequestParam(required = false) LocalDate expiresOn,
                         @RequestParam(required = false) String serialNumbers, @RequestParam String reason,
                         HttpSession session, RedirectAttributes redirect) {
        return update(() -> inventory.adjust(actor(session), entityId(session), reference, binId, skuId,
                signedQuantity, unitCode, unitCost, date, lotCode, expiresOn,
                splitSerials(serialNumbers), reason), "Stock adjustment posted.", redirect, "/inventory");
    }

    /** Records a quantity return against a previously issued movement line. */
    @PostMapping("/inventory/returns")
    public String receiveReturn(@RequestParam String reference, @RequestParam long issueMovementId,
                                @RequestParam int issueLineNumber, @RequestParam long destinationBinId,
                                @RequestParam BigDecimal quantity, @RequestParam LocalDate date,
                                @RequestParam boolean restockable, @RequestParam String reason,
                                HttpSession session, RedirectAttributes redirect) {
        return update(() -> inventory.receiveReturn(actor(session), entityId(session), reference,
                issueMovementId, issueLineNumber, destinationBinId, quantity, date, restockable, reason),
                "Inventory return recorded.", redirect, "/inventory");
    }

    /** Sets or clears a per-bin low-stock threshold. */
    @PostMapping("/inventory/reorder-points")
    public String setReorderPoint(@RequestParam long binId, @RequestParam long skuId,
                                  @RequestParam(required = false) BigDecimal threshold,
                                  HttpSession session, RedirectAttributes redirect) {
        return update(() -> inventory.setReorderPoint(actor(session), entityId(session), binId, skuId, threshold),
                "Reorder threshold saved.", redirect, "/inventory");
    }

    /** Renders exact physical batch/serial genealogy without changing stock or financial state. */
    @GetMapping("/inventory/trace")
    public String trace(@RequestParam long skuId, @RequestParam String batchCode,
                        @RequestParam(defaultValue = "0") int page, HttpSession session, Model model) {
        if (page < 0 || page > 1000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid trace page.");
        }
        try {
            var trace = inventory.traceBatch(actor(session), entityId(session), skuId, batchCode, page, 20);
            model.addAttribute("trace", trace);
            model.addAttribute("skuId", skuId);
            model.addAttribute("batchCode", batchCode.strip());
            model.addAttribute("page", page);
            return "inventory/trace";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Shows filtered immutable inventory movement history. */
    @GetMapping("/inventory/movements")
    public String movements(@RequestParam(defaultValue = "") String text,
                            @RequestParam(defaultValue = "0") int page,
                            HttpSession session, Model model) {
        try {
            model.addAttribute("actor", actor(session));
            model.addAttribute("text", text);
            model.addAttribute("page", page);
            model.addAttribute("movements",
                    inventory.searchMovements(actor(session), entityId(session), text, page, 20));
            return "inventory/movements";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Searches lot balances and displays expiration details. */
    @GetMapping("/inventory/lots")
    public String lots(@RequestParam(defaultValue = "") String text,
                       @RequestParam(defaultValue = "0") int page,
                       HttpSession session, Model model) {
        try {
            model.addAttribute("text", text);
            model.addAttribute("page", page);
            model.addAttribute("lots", inventory.searchLots(actor(session), entityId(session), text, page, 50));
            return "inventory/lots";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Searches serial identities and their last known status/location. */
    @GetMapping("/inventory/serials")
    public String serials(@RequestParam(defaultValue = "") String text,
                          @RequestParam(defaultValue = "0") int page,
                          HttpSession session, Model model) {
        try {
            model.addAttribute("text", text);
            model.addAttribute("page", page);
            model.addAttribute("serials",
                    inventory.searchSerials(actor(session), entityId(session), text, page, 50));
            return "inventory/serials";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Shows FIFO valuation rows. */
    @GetMapping("/inventory/valuation")
    public String valuation(@RequestParam(required = false) Long warehouseId,
                            HttpSession session, Model model) {
        try {
            model.addAttribute("valuation",
                    inventory.valuation(actor(session), entityId(session), warehouseId));
            return "inventory/valuation";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    private String update(Runnable action, String message, RedirectAttributes redirect, String destination) {
        try {
            action.run();
            redirect.addFlashAttribute("message", message);
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:" + destination;
    }

    private String create(java.util.function.Supplier<Long> action, String message,
                          RedirectAttributes redirect, String destinationPrefix) {
        try {
            long id = action.get();
            redirect.addFlashAttribute("message", message);
            return "redirect:" + destinationPrefix + id;
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/inventory";
        }
    }

    private static StockItemRequest item(long skuId, BigDecimal quantity, String unitCode,
                                         BigDecimal unitCost, String lotCode, LocalDate expiresOn,
                                         String serializedNumbers, String memo) {
        return new StockItemRequest(skuId, quantity, unitCode, unitCost, lotCode, expiresOn,
                splitSerials(serializedNumbers), memo);
    }

    private static List<String> splitSerials(String values) {
        if (values == null || values.isBlank()) {
            return List.of();
        }
        return List.of(values.split("\\s*,\\s*"));
    }

    private Actor actor(HttpSession session) {
        Object selected = session.getAttribute("persona");
        return platform.localActor(selected instanceof String value ? value : "viewer");
    }

    private static long entityId(HttpSession session) {
        Object value = session.getAttribute("entityId");
        return value instanceof Number number ? number.longValue() : 1L;
    }

    private static ResponseStatusException notFoundOrBadRequest(IllegalArgumentException ex) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage(), ex);
    }
}
