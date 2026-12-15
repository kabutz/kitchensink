// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.web;

import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.ExceptionResolution;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.fulfillment.api.PickWaveStatus;
import org.kitchensink.erp.fulfillment.api.ReturnCondition;
import org.kitchensink.erp.fulfillment.api.ReturnLineRequest;
import org.kitchensink.erp.fulfillment.api.ShipmentStatus;
import org.kitchensink.erp.fulfillment.api.TrackingEventType;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.sales.api.SalesOrder;
import org.kitchensink.erp.sales.api.SalesReservation;
import org.kitchensink.erp.sales.api.SalesReturnStatus;
import org.kitchensink.erp.sales.api.SalesService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Provides warehouse pick, pack, carrier simulation, delivery and return inspection screens. */
@Controller
public class FulfillmentController {
    private static final Set<String> UNPICKABLE_ORDERS =
            Set.of("DRAFT", "ON_HOLD", "CANCELLED", "FULFILLED");
    private final FulfillmentService fulfillment;
    private final SalesService sales;
    private final InventoryService inventory;
    private final PlatformService platform;
    private final Clock clock;

    /** Creates the local Fulfillment operator routes.
     * @param fulfillment Fulfillment workflows
     * @param sales order and reservation queries
     * @param inventory warehouse and return destination queries
     * @param platform persona and entity access
     * @param clock deterministic local date source
     */
    public FulfillmentController(FulfillmentService fulfillment, SalesService sales,
                                 InventoryService inventory, PlatformService platform,
                                 @Qualifier("fulfillmentClock") Clock clock) {
        this.fulfillment = fulfillment;
        this.sales = sales;
        this.inventory = inventory;
        this.platform = platform;
        this.clock = clock;
    }

    /** Shows filterable pick, dispatch, exception and return queues.
     * @param text literal search text
     * @param waveStatus optional wave filter
     * @param shipmentStatus optional shipment filter
     * @param returnStatus optional return filter
     * @param page wave page
     * @param session current local session
     * @param model view model
     * @return Fulfillment workbench
     */
    @GetMapping("/fulfillment")
    public String home(@RequestParam(defaultValue = "") String text,
                       @RequestParam(required = false) PickWaveStatus waveStatus,
                       @RequestParam(required = false) ShipmentStatus shipmentStatus,
                       @RequestParam(defaultValue = "") String returnStatus,
                       @RequestParam(defaultValue = "0") int page,
                       HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            int size = platform.entityPageSize(actor, entityId);
            model.addAttribute("actor", actor);
            model.addAttribute("text", text);
            model.addAttribute("waveStatus", waveStatus);
            model.addAttribute("shipmentStatus", shipmentStatus);
            model.addAttribute("returnStatus", returnStatus);
            model.addAttribute("page", page);
            model.addAttribute("waveStatuses", PickWaveStatus.values());
            model.addAttribute("shipmentStatuses", ShipmentStatus.values());
            model.addAttribute("waves", fulfillment.searchPickWaves(actor, entityId, text, waveStatus, page, size));
            model.addAttribute("shipments",
                    fulfillment.searchShipments(actor, entityId, text, shipmentStatus, page, size));
            model.addAttribute("exceptions", fulfillment.searchExceptions(actor, entityId, true, 0, size));
            model.addAttribute("returns",
                    fulfillment.searchReturns(actor, entityId, text, returnStatus, page, size));
            model.addAttribute("orderOptions", pickableOrders(actor, entityId));
            model.addAttribute("approvedReturns", sales.searchReturns(actor, entityId, "",
                    SalesReturnStatus.APPROVED, 0, 50).entries());
            model.addAttribute("today", LocalDate.now(clock.withZone(ZoneOffset.UTC)));
            return "fulfillment/index";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Shows wave lines, picking operations and its shipment if already created.
     * @param id wave identifier
     * @param session current session
     * @param model view model
     * @return wave detail
     */
    @GetMapping("/fulfillment/waves/{id}")
    public String wave(@PathVariable long id, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            var wave = fulfillment.pickWave(actor, entityId, id);
            model.addAttribute("actor", actor);
            model.addAttribute("wave", wave);
            model.addAttribute("shipments", fulfillment.searchShipments(actor, entityId,
                    wave.reference(), null, 0, 10).entries());
            model.addAttribute("today", LocalDate.now(clock.withZone(ZoneOffset.UTC)));
            return "fulfillment/wave-detail";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Creates a wave from checked active reservations on one submitted order.
     * @param reference wave reference
     * @param salesOrderId Sales order
     * @param reservationIds selected Sales reservations
     * @param session current session
     * @param redirect flash feedback
     * @return wave detail redirect
     */
    @PostMapping("/fulfillment/waves")
    public String createWave(@RequestParam String reference, @RequestParam long salesOrderId,
                             @RequestParam(required = false) List<Long> reservationIds,
                             HttpSession session, RedirectAttributes redirect) {
        return create(() -> fulfillment.createPickWave(actor(session), entityId(session), reference,
                        salesOrderId, reservationIds),
                "Pick wave created as a draft.", "/fulfillment/waves/", "/fulfillment", redirect);
    }

    /** Releases a draft wave to the picking board.
     * @param id wave identifier
     * @param session current session
     * @param redirect flash feedback
     * @return wave redirect
     */
    @PostMapping("/fulfillment/waves/{id}/release")
    public String releaseWave(@PathVariable long id, HttpSession session, RedirectAttributes redirect) {
        return update(() -> fulfillment.releasePickWave(actor(session), entityId(session), id),
                "Pick wave released.", "/fulfillment/waves/" + id, redirect);
    }

    /** Confirms a pick for the exact reserved quantity.
     * @param id wave identifier
     * @param line line number
     * @param quantity physically picked quantity
     * @param session current session
     * @param redirect flash feedback
     * @return wave redirect
     */
    @PostMapping("/fulfillment/waves/{id}/pick/{line}")
    public String recordPick(@PathVariable long id, @PathVariable int line, @RequestParam BigDecimal quantity,
                             HttpSession session, RedirectAttributes redirect) {
        return update(() -> fulfillment.recordPick(actor(session), entityId(session), id, line, quantity),
                "Pick recorded.", "/fulfillment/waves/" + id, redirect);
    }

    /** Cancels an unpicked wave and returns its reservations to Sales backlog.
     * @param id wave identifier
     * @param reason cancellation reason
     * @param session current session
     * @param redirect flash feedback
     * @return wave redirect
     */
    @PostMapping("/fulfillment/waves/{id}/cancel")
    public String cancelWave(@PathVariable long id, @RequestParam String reason,
                             HttpSession session, RedirectAttributes redirect) {
        return update(() -> fulfillment.cancelPickWave(actor(session), entityId(session), id, reason),
                "Pick wave cancelled and reservations released.", "/fulfillment/waves/" + id, redirect);
    }

    /** Creates a destination snapshot for a fully picked wave.
     * @param reference shipment reference
     * @param waveId source wave
     * @param recipient destination recipient
     * @param address street address
     * @param city destination city
     * @param postalCode destination postal code
     * @param countryCode two-letter country
     * @param session current session
     * @param redirect flash feedback
     * @return shipment detail redirect
     */
    @PostMapping("/fulfillment/shipments")
    public String createShipment(@RequestParam String reference, @RequestParam long waveId,
                                 @RequestParam String recipient, @RequestParam String address,
                                 @RequestParam String city, @RequestParam String postalCode,
                                 @RequestParam String countryCode, HttpSession session,
                                 RedirectAttributes redirect) {
        return create(() -> fulfillment.createShipment(actor(session), entityId(session), reference, waveId,
                        recipient, address, city, postalCode, countryCode),
                "Shipment draft created; stock has not been issued.", "/fulfillment/shipments/",
                "/fulfillment/waves/" + waveId, redirect);
    }

    /** Shows shipment packing, rate and tracking operations.
     * @param id shipment identifier
     * @param session current session
     * @param model view model
     * @return shipment details
     */
    @GetMapping("/fulfillment/shipments/{id}")
    public String shipment(@PathVariable long id, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            model.addAttribute("actor", actor);
            var shipment = fulfillment.shipment(actor, entityId, id);
            model.addAttribute("shipment", shipment);
            model.addAttribute("selectedRate", shipment.selectedRateId() == null ? null : shipment.rates().stream()
                    .filter(rate -> rate.id() == shipment.selectedRateId()).findFirst().orElse(null));
            model.addAttribute("stockEffects", fulfillment.shipmentStockEffects(actor, entityId, id));
            model.addAttribute("wave", fulfillment.pickWave(actor, entityId, shipment.waveId()));
            model.addAttribute("eventTypes", TrackingEventType.values());
            model.addAttribute("exceptionResolutions", ExceptionResolution.values());
            model.addAttribute("rateRequestKey", "RATE-" + UUID.randomUUID());
            model.addAttribute("today", LocalDate.now(clock.withZone(ZoneOffset.UTC)));
            model.addAttribute("trackingTime", LocalDateTime.now(clock.withZone(ZoneOffset.UTC))
                    .format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")));
            return "fulfillment/shipment-detail";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Adds a package and dimensions to an editable shipment.
     * @param shipmentId shipment identifier
     * @param reference package reference
     * @param packaging packaging label
     * @param weightKg gross kilograms
     * @param lengthCm package length
     * @param widthCm package width
     * @param heightCm package height
     * @param session current session
     * @param redirect flash feedback
     * @return shipment redirect
     */
    @PostMapping("/fulfillment/shipments/{shipmentId}/parcels")
    public String createParcel(@PathVariable long shipmentId, @RequestParam String reference,
                               @RequestParam String packaging, @RequestParam BigDecimal weightKg,
                               @RequestParam BigDecimal lengthCm, @RequestParam BigDecimal widthCm,
                               @RequestParam BigDecimal heightCm, HttpSession session,
                               RedirectAttributes redirect) {
        return create(() -> fulfillment.createParcel(actor(session), entityId(session), shipmentId, reference,
                        packaging, weightKg, lengthCm, widthCm, heightCm),
                "Parcel created.", "/fulfillment/shipments/" + shipmentId,
                "/fulfillment/shipments/" + shipmentId, redirect);
    }

    /** Assigns picked quantity to one parcel.
     * @param shipmentId shipment identifier
     * @param parcelId parcel identifier
     * @param waveLineNumber picked line number
     * @param quantity packed quantity
     * @param session current session
     * @param redirect flash feedback
     * @return shipment redirect
     */
    @PostMapping("/fulfillment/shipments/{shipmentId}/parcels/{parcelId}/lines")
    public String addParcelLine(@PathVariable long shipmentId, @PathVariable long parcelId,
                                @RequestParam int waveLineNumber, @RequestParam BigDecimal quantity,
                                HttpSession session, RedirectAttributes redirect) {
        return update(() -> fulfillment.addParcelLine(actor(session), entityId(session),
                        shipmentId, parcelId, waveLineNumber, quantity),
                "Parcel line assigned.", "/fulfillment/shipments/" + shipmentId, redirect);
    }

    /** Removes a parcel-line assignment so packing can be corrected before freeze.
     * @param shipmentId shipment identifier
     * @param parcelId parcel identifier
     * @param waveLineNumber picked line number
     * @param session current session
     * @param redirect flash feedback
     * @return shipment redirect
     */
    @PostMapping("/fulfillment/shipments/{shipmentId}/parcels/{parcelId}/lines/{waveLineNumber}/remove")
    public String removeParcelLine(@PathVariable long shipmentId, @PathVariable long parcelId,
                                   @PathVariable int waveLineNumber, HttpSession session,
                                   RedirectAttributes redirect) {
        return update(() -> fulfillment.removeParcelLine(actor(session), entityId(session),
                        shipmentId, parcelId, waveLineNumber),
                "Parcel line removed.", "/fulfillment/shipments/" + shipmentId, redirect);
    }

    /** Simulates local carrier rates for the current package weights.
     * @param shipmentId shipment identifier
     * @param requestKey idempotency key rendered into the form
     * @param session current session
     * @param redirect flash feedback
     * @return shipment redirect
     */
    @PostMapping("/fulfillment/shipments/{shipmentId}/rates")
    public String simulateRates(@PathVariable long shipmentId, @RequestParam String requestKey,
                                HttpSession session, RedirectAttributes redirect) {
        return update(() -> fulfillment.simulateRates(actor(session), entityId(session), shipmentId, requestKey),
                "Local carrier-rate simulation completed; no carrier was contacted.",
                "/fulfillment/shipments/" + shipmentId, redirect);
    }

    /** Selects a locally simulated rate.
     * @param shipmentId shipment identifier
     * @param rateId quote identifier
     * @param session current session
     * @param redirect flash feedback
     * @return shipment redirect
     */
    @PostMapping("/fulfillment/shipments/{shipmentId}/rates/select")
    public String selectRate(@PathVariable long shipmentId, @RequestParam long rateId,
                             HttpSession session, RedirectAttributes redirect) {
        return update(() -> fulfillment.selectRate(actor(session), entityId(session), shipmentId, rateId),
                "Carrier rate selected.", "/fulfillment/shipments/" + shipmentId, redirect);
    }

    /** Freezes parcel contents and selected rate as a packing slip.
     * @param shipmentId shipment identifier
     * @param session current session
     * @param redirect flash feedback
     * @return packing-slip redirect
     */
    @PostMapping("/fulfillment/shipments/{shipmentId}/packed")
    public String markPacked(@PathVariable long shipmentId, HttpSession session, RedirectAttributes redirect) {
        return update(() -> fulfillment.markPacked(actor(session), entityId(session), shipmentId),
                "Packing slip frozen; no stock has been issued.",
                "/fulfillment/packing-slips/" + shipmentId, redirect);
    }

    /** Renders the immutable packing slip.
     * @param id shipment identifier
     * @param session current session
     * @param model view model
     * @return packing-slip page
     */
    @GetMapping("/fulfillment/packing-slips/{id}")
    public String packingSlip(@PathVariable long id, HttpSession session, Model model) {
        try {
            model.addAttribute("shipment", fulfillment.packingSlip(actor(session), entityId(session), id));
            return "fulfillment/packing-slip";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Confirms shipment and atomically issues reservations and reconciles Sales quantities.
     * @param id shipment identifier
     * @param session current session
     * @param redirect flash feedback
     * @return shipment redirect
     */
    @PostMapping("/fulfillment/shipments/{id}/confirm")
    public String confirmShipment(@PathVariable long id, HttpSession session, RedirectAttributes redirect) {
        return update(() -> fulfillment.confirmShipment(actor(session), entityId(session), id),
                "Shipment confirmed; Inventory issue and Sales update committed together.",
                "/fulfillment/shipments/" + id, redirect);
    }

    /** Dispatches a stock-confirmed shipment to the simulated carrier.
     * @param id shipment identifier
     * @param session current session
     * @param redirect flash feedback
     * @return shipment redirect
     */
    @PostMapping("/fulfillment/shipments/{id}/dispatch")
    public String dispatchShipment(@PathVariable long id, HttpSession session, RedirectAttributes redirect) {
        return update(() -> fulfillment.dispatchShipment(actor(session), entityId(session), id),
                "Shipment dispatched to the local carrier simulation.",
                "/fulfillment/shipments/" + id, redirect);
    }

    /** Records a simulated tracking event from the operator console.
     * @param id shipment identifier
     * @param carrierEventId retry key
     * @param type event milestone
     * @param occurredAt carrier-local form timestamp interpreted as UTC
     * @param detail event detail
     * @param recipientName delivery recipient
     * @param proofReference local proof record
     * @param session current session
     * @param redirect flash feedback
     * @return shipment redirect
     */
    @PostMapping("/fulfillment/shipments/{id}/tracking")
    public String recordTracking(@PathVariable long id, @RequestParam String carrierEventId,
                                 @RequestParam TrackingEventType type,
                                 @RequestParam LocalDateTime occurredAt, @RequestParam String detail,
                                 @RequestParam(defaultValue = "") String recipientName,
                                 @RequestParam(defaultValue = "") String proofReference,
                                 HttpSession session, RedirectAttributes redirect) {
        return create(() -> fulfillment.recordTrackingEvent(actor(session), entityId(session), id, carrierEventId,
                        type, occurredAt.toInstant(ZoneOffset.UTC), detail, recipientName, proofReference),
                "Simulated tracking event recorded.", "/fulfillment/shipments/" + id,
                "/fulfillment/shipments/" + id, redirect);
    }

    /** Opens an operator-reported shipment exception.
     * @param id shipment identifier
     * @param type exception category
     * @param detail observed facts
     * @param session current session
     * @param redirect flash feedback
     * @return shipment redirect
     */
    @PostMapping("/fulfillment/shipments/{id}/exceptions")
    public String openException(@PathVariable long id, @RequestParam String type, @RequestParam String detail,
                                HttpSession session, RedirectAttributes redirect) {
        return create(() -> fulfillment.openException(actor(session), entityId(session), id, type, detail),
                "Shipment exception opened.", "/fulfillment/shipments/" + id,
                "/fulfillment/shipments/" + id, redirect);
    }

    /** Resolves a shipment exception.
     * @param id exception identifier
     * @param resolution decision
     * @param notes resolution details
     * @param session current session
     * @param redirect flash feedback
     * @return fulfillment workbench
     */
    @PostMapping("/fulfillment/exceptions/{id}/resolve")
    public String resolveException(@PathVariable long id, @RequestParam ExceptionResolution resolution,
                                   @RequestParam String notes, HttpSession session,
                                   RedirectAttributes redirect) {
        return update(() -> fulfillment.resolveException(actor(session), entityId(session), id, resolution, notes),
                "Shipment exception resolved.", "/fulfillment", redirect);
    }

    /** Receives selected quantities from an approved Sales return into quarantine.
     * @param reference receipt reference
     * @param salesReturnId approved Sales return
     * @param salesLineNumber selected order line numbers
     * @param quantity received quantities
     * @param session current session
     * @param redirect flash feedback
     * @return return detail redirect
     */
    @PostMapping("/fulfillment/returns")
    public String receiveReturn(@RequestParam String reference, @RequestParam long salesReturnId,
                                @RequestParam List<String> salesLineNumber, @RequestParam List<String> quantity,
                                HttpSession session, RedirectAttributes redirect) {
        return create(() -> fulfillment.receiveReturn(actor(session), entityId(session), reference,
                        salesReturnId, returnLines(salesLineNumber, quantity)),
                "Return received into quarantine; it is not available stock.",
                "/fulfillment/returns/", "/fulfillment", redirect);
    }

    /** Shows a quarantine receipt and inspection controls.
     * @param id receipt identifier
     * @param session current session
     * @param model view model
     * @return return receipt detail
     */
    @GetMapping("/fulfillment/returns/{id}")
    public String returnDetail(@PathVariable long id, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            model.addAttribute("actor", actor);
            model.addAttribute("returnDocument", fulfillment.returnDocument(actor, entityId, id));
            model.addAttribute("stockEffects", fulfillment.returnStockEffects(actor, entityId, id));
            model.addAttribute("conditions", List.of(ReturnCondition.RESTOCKABLE, ReturnCondition.DAMAGED));
            model.addAttribute("bins", inventory.bins(actor, entityId).stream().filter(bin -> bin.active()).toList());
            model.addAttribute("today", LocalDate.now(clock.withZone(ZoneOffset.UTC)));
            return "fulfillment/return-detail";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Records a one-time return inspection.
     * @param id receipt identifier
     * @param line receipt line number
     * @param condition inspection outcome
     * @param notes inspection observations
     * @param session current session
     * @param redirect flash feedback
     * @return return detail redirect
     */
    @PostMapping("/fulfillment/returns/{id}/inspect/{line}")
    public String inspectReturn(@PathVariable long id, @PathVariable int line,
                                @RequestParam ReturnCondition condition, @RequestParam String notes,
                                HttpSession session, RedirectAttributes redirect) {
        return update(() -> fulfillment.inspectReturnLine(actor(session), entityId(session),
                        id, line, condition, notes),
                "Return inspection recorded.", "/fulfillment/returns/" + id, redirect);
    }

    /** Posts restockable goods and scraps damaged goods after inspection.
     * @param id receipt identifier
     * @param destinationBinId Inventory destination bin
     * @param date stock movement date
     * @param session current session
     * @param redirect flash feedback
     * @return return detail redirect
     */
    @PostMapping("/fulfillment/returns/{id}/post")
    public String postReturn(@PathVariable long id, @RequestParam long destinationBinId,
                             @RequestParam LocalDate date, HttpSession session,
                             RedirectAttributes redirect) {
        return update(() -> fulfillment.postReturnDisposition(actor(session), entityId(session),
                        id, destinationBinId, date),
                "Return disposition posted to Inventory; damaged goods were not made available.",
                "/fulfillment/returns/" + id, redirect);
    }

    private List<OrderPickOptions> pickableOrders(Actor actor, long entityId) {
        List<SalesOrder> orders = sales.searchOrders(actor, entityId, "", null, 0, 50).entries();
        ArrayList<OrderPickOptions> result = new ArrayList<>();
        for (SalesOrder order : orders) {
            if (UNPICKABLE_ORDERS.contains(order.status().name())) {
                continue;
            }
            List<ReservationOption> reservations = sales.reservations(actor, entityId, order.id()).stream()
                    .filter(row -> "ACTIVE".equals(row.status()))
                    .map(row -> new ReservationOption(row, order.lines().stream()
                            .filter(line -> line.lineNumber() == row.lineNumber()).findFirst().orElse(null)))
                    .filter(row -> row.line() != null).toList();
            if (!reservations.isEmpty()) {
                result.add(new OrderPickOptions(order, reservations));
            }
        }
        return List.copyOf(result);
    }

    private List<ReturnLineRequest> returnLines(List<String> lineNumbers, List<String> quantities) {
        if (lineNumbers.size() != quantities.size()) {
            throw new IllegalArgumentException("Each return line must include a matching quantity.");
        }
        ArrayList<ReturnLineRequest> lines = new ArrayList<>();
        for (int i = 0; i < lineNumbers.size(); i++) {
            String lineNumber = value(lineNumbers.get(i));
            String lineQuantity = value(quantities.get(i));
            if (lineNumber.isEmpty() && lineQuantity.isEmpty()) {
                continue;
            }
            if (lineNumber.isEmpty() || lineQuantity.isEmpty()) {
                throw new IllegalArgumentException("Provide both a Sales line and its received quantity.");
            }
            lines.add(new ReturnLineRequest(Integer.parseInt(lineNumber), new BigDecimal(lineQuantity)));
        }
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("Enter at least one approved return line.");
        }
        return List.copyOf(lines);
    }

    private String update(Runnable operation, String message, String destination, RedirectAttributes redirect) {
        try {
            operation.run();
            redirect.addFlashAttribute("message", message);
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:" + destination;
    }

    private String create(Supplier<Long> operation, String message, String destinationPrefix,
                          String failureDestination, RedirectAttributes redirect) {
        try {
            long id = operation.get();
            redirect.addFlashAttribute("message", message);
            return "redirect:" + destinationPrefix + id;
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:" + failureDestination;
        }
    }

    private static String value(String text) {
        return text == null ? "" : text.trim();
    }

    private Actor actor(HttpSession session) {
        Object selected = session.getAttribute("persona");
        return platform.localActor(selected instanceof String value ? value : "viewer");
    }

    private long entityId(HttpSession session) {
        Object selected = session.getAttribute("entityId");
        return selected instanceof Number number ? number.longValue() : 1L;
    }

    /** UI-only summary of reservation choices; persisted snapshots stay in the service. */
    private record OrderPickOptions(SalesOrder order, List<ReservationOption> reservations) {}

    /** UI-only pairing of a Sales reservation and its order-line snapshot. */
    private record ReservationOption(SalesReservation reservation,
                                    org.kitchensink.erp.sales.api.SalesOrderLine line) {}

}
