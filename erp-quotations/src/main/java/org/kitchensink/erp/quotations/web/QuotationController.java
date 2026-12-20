// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quotations.web;

import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.platform.api.StandalonePrintView;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.quotations.api.QuotationConversionLineRequest;
import org.kitchensink.erp.quotations.api.QuotationLine;
import org.kitchensink.erp.quotations.api.QuotationLineRequest;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.quotations.api.QuotationStatus;
import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Provides quote pipeline, review, proposal and conversion eligibility screens. */
@Controller
public class QuotationController {
    private final QuotationService quotations;
    private final PlatformService platform;
    private final CrmService crm;
    private final CatalogService catalog;
    private final PricingService pricing;
    private final Clock clock;

    /** Creates quote routes using only public contracts. */
    public QuotationController(QuotationService quotations, PlatformService platform, CrmService crm,
                               CatalogService catalog, PricingService pricing,
                               @Qualifier("quotationClock") Clock clock) {
        this.quotations = quotations;
        this.platform = platform;
        this.crm = crm;
        this.catalog = catalog;
        this.pricing = pricing;
        this.clock = clock;
    }

    /** Shows a filterable quote pipeline and quote builder. */
    @GetMapping("/quotations")
    public String home(@RequestParam(defaultValue = "") String text,
                       @RequestParam(required = false) QuotationStatus status,
                       @RequestParam(defaultValue = "0") int page, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            int size = platform.entityPageSize(actor, entityId);
            model.addAttribute("actor", actor);
            model.addAttribute("text", text);
            model.addAttribute("status", status);
            model.addAttribute("page", page);
            model.addAttribute("quotes", quotations.searchQuotes(actor, entityId, text, status, page, size));
            model.addAttribute("approvalInbox",
                    quotations.searchQuotes(actor, entityId, "", QuotationStatus.SUBMITTED, 0, size));
            model.addAttribute("policy", quotations.policy(actor, entityId));
            model.addAttribute("customers", crm.searchAccounts(actor, entityId, "", 0, 100).entries().stream()
                    .filter(account -> account.customerIdentifier() != null
                            && account.mergedIntoAccountId() == null).toList());
            model.addAttribute("skus", catalog.searchSkus(actor, entityId, "", null, null,
                    CatalogLifecycle.ACTIVE, null, 0, 100).entries());
            model.addAttribute("priceBooks", pricing.searchPriceBooks(actor, entityId, "", null,
                    PricingStatus.ACTIVE, 0, 100).entries());
            model.addAttribute("revisionStatuses", QuotationStatus.values());
            return "quotations/index";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Reads one quote, current revision, alternatives and lifecycle history. */
    @GetMapping("/quotations/{id}")
    public String detail(@PathVariable long id, HttpSession session, Model model) {
        return detailView(id, session, model, "quotations/detail");
    }

    /** Renders a printable, local HTML proposal without generating or sending a file. */
    @StandalonePrintView
    @GetMapping("/quotations/{id}/proposal")
    public String proposal(@PathVariable long id, HttpSession session, Model model) {
        return detailView(id, session, model, "quotations/proposal");
    }

    /** Shows the complete revision builder for an existing quote. */
    @GetMapping("/quotations/{id}/revise")
    public String reviseForm(@PathVariable long id, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            model.addAttribute("actor", actor);
            model.addAttribute("quote", quotations.quote(actor, entityId, id));
            model.addAttribute("customers", crm.searchAccounts(actor, entityId, "", 0, 100).entries().stream()
                    .filter(account -> account.customerIdentifier() != null
                            && account.mergedIntoAccountId() == null).toList());
            model.addAttribute("skus", catalog.searchSkus(actor, entityId, "", null, null,
                    CatalogLifecycle.ACTIVE, null, 0, 100).entries());
            model.addAttribute("priceBooks", pricing.searchPriceBooks(actor, entityId, "", null,
                    PricingStatus.ACTIVE, 0, 100).entries());
            return "quotations/revise";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Saves entity-level discount and margin review thresholds. */
    @PostMapping("/quotations/settings")
    public String configure(@RequestParam BigDecimal discountApprovalPercent,
                            @RequestParam BigDecimal minimumMarginPercent,
                            HttpSession session, RedirectAttributes redirect) {
        return update(() -> quotations.configure(actor(session), entityId(session),
                discountApprovalPercent, minimumMarginPercent), "Quotation policy saved.",
                "/quotations", redirect);
    }

    /** Creates a quote and its first priced draft revision from repeated builder rows. */
    @PostMapping("/quotations")
    public String create(@RequestParam String reference, @RequestParam long accountId,
                         @RequestParam LocalDate validThrough, @RequestParam long priceBookId,
                         @RequestParam String countryCode, @RequestParam String selectedAlternative,
                         @RequestParam List<String> alternativeCodes,
                         @RequestParam List<String> alternativeNames,
                         @RequestParam List<Long> skuIds, @RequestParam List<String> quantities,
                         @RequestParam List<String> unitCodes, @RequestParam List<String> optionalFlags,
                         @RequestParam List<String> leadDays, @RequestParam List<String> unitCosts,
                         HttpSession session, RedirectAttributes redirect) {
        try {
            List<QuotationLineRequest> lines = parseLines(alternativeCodes, alternativeNames, skuIds,
                    quantities, unitCodes, optionalFlags, leadDays, unitCosts);
            long id = quotations.createQuote(actor(session), entityId(session), reference, accountId,
                    validThrough, priceBookId, countryCode, selectedAlternative, lines);
            redirect.addFlashAttribute("message", "Quotation draft created.");
            return "redirect:/quotations/" + id;
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/quotations";
        }
    }

    /** Creates an immutable next revision with newly calculated price snapshots. */
    @PostMapping("/quotations/{id}/revisions")
    public String createRevision(@PathVariable long id, @RequestParam LocalDate validThrough,
                                 @RequestParam long priceBookId, @RequestParam String countryCode,
                                 @RequestParam String selectedAlternative,
                                 @RequestParam List<String> alternativeCodes,
                                 @RequestParam List<String> alternativeNames,
                                 @RequestParam List<Long> skuIds, @RequestParam List<String> quantities,
                                 @RequestParam List<String> unitCodes, @RequestParam List<String> optionalFlags,
                                 @RequestParam List<String> leadDays, @RequestParam List<String> unitCosts,
                                 HttpSession session, RedirectAttributes redirect) {
        try {
            int revision = quotations.reviseQuote(actor(session), entityId(session), id, validThrough,
                    priceBookId, countryCode, selectedAlternative,
                    parseLines(alternativeCodes, alternativeNames, skuIds, quantities, unitCodes,
                            optionalFlags, leadDays, unitCosts));
            redirect.addFlashAttribute("message", "Quotation revision " + revision + " created.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/quotations/" + id;
    }

    /** Submits the current draft revision to the approval inbox. */
    @PostMapping("/quotations/{id}/submit")
    public String submit(@PathVariable long id, @RequestParam int revision,
                         HttpSession session, RedirectAttributes redirect) {
        return update(() -> quotations.submitRevision(actor(session), entityId(session), id, revision),
                "Quotation revision submitted for review.", "/quotations/" + id, redirect);
    }

    /** Approves or rejects a submitted quote revision. */
    @PostMapping("/quotations/{id}/decision")
    public String decision(@PathVariable long id, @RequestParam int revision, @RequestParam String decision,
                           @RequestParam String note, HttpSession session, RedirectAttributes redirect) {
        return update(() -> {
            if ("APPROVE".equals(decision)) {
                quotations.approveRevision(actor(session), entityId(session), id, revision, note);
            } else if ("REJECT".equals(decision)) {
                quotations.rejectRevision(actor(session), entityId(session), id, revision, note);
            } else {
                throw new IllegalArgumentException("Select APPROVE or REJECT.");
            }
        }, "Quotation review recorded.", "/quotations/" + id, redirect);
    }

    /** Expires an approved revision after its inclusive valid-through date. */
    @PostMapping("/quotations/{id}/expire")
    public String expire(@PathVariable long id, @RequestParam int revision,
                         @RequestParam LocalDate businessDate, HttpSession session, RedirectAttributes redirect) {
        return update(() -> quotations.expireRevision(actor(session), entityId(session), id,
                revision, businessDate), "Quotation revision expired.", "/quotations/" + id, redirect);
    }

    /** Cancels the current unaccepted quotation revision on the configured business date. */
    @PostMapping("/quotations/{id}/cancel")
    public String cancel(@PathVariable long id, @RequestParam String reason,
                         HttpSession session, RedirectAttributes redirect) {
        return update(() -> quotations.cancelQuote(actor(session), entityId(session), id, reason),
                "Quotation cancelled.", "/quotations/" + id, redirect);
    }

    /** Records customer acceptance of the approved configuration and chosen options. */
    @PostMapping("/quotations/{id}/accept")
    public String accept(@PathVariable long id, @RequestParam int revision,
                         @RequestParam String alternativeCode, @RequestParam(defaultValue = "") String optionalLineNumbers,
                         HttpSession session, RedirectAttributes redirect) {
        return update(() -> quotations.acceptRevision(actor(session), entityId(session), id, revision,
                alternativeCode, parseIntegers(optionalLineNumbers)), "Customer acceptance captured.",
                "/quotations/" + id, redirect);
    }

    /** Records accepted quantities as order-eligible without reserving or issuing stock. */
    @PostMapping("/quotations/{id}/conversions")
    public String conversion(@PathVariable long id, @RequestParam String reference,
                             @RequestParam List<Integer> lineNumbers, @RequestParam List<String> quantities,
                             HttpSession session, RedirectAttributes redirect) {
        return update(() -> quotations.recordConversion(actor(session), entityId(session), id, reference,
                parseConversionLines(lineNumbers, quantities)), "Conversion eligibility recorded; no order or stock reservation was created.",
                "/quotations/" + id, redirect);
    }

    private String detailView(long id, HttpSession session, Model model, String template) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            var quote = quotations.quote(actor, entityId, id);
            var revision = quotations.revision(actor, entityId, id, quote.currentRevision());
            var lines = quotations.lines(actor, entityId, id, quote.currentRevision());
            List<QuotationRevisionDiffRow> revisionDiff = List.of();
            if (quote.currentRevision() > 1) {
                var previous = quotations.lines(actor, entityId, id, quote.currentRevision() - 1);
                Map<Integer, QuotationLine> byNumber = new TreeMap<>();
                previous.forEach(line -> byNumber.put(line.lineNumber(), line));
                lines.forEach(line -> byNumber.putIfAbsent(line.lineNumber(), null));
                revisionDiff = byNumber.keySet().stream()
                        .map(number -> new QuotationRevisionDiffRow(number, byNumber.get(number),
                                lines.stream().filter(line -> line.lineNumber() == number).findFirst().orElse(null)))
                        .toList();
            }
            model.addAttribute("actor", actor);
            model.addAttribute("quote", quote);
            model.addAttribute("revision", revision);
            model.addAttribute("lines", lines);
            model.addAttribute("revisionDiff", revisionDiff);
            model.addAttribute("alternatives", quotations.alternatives(actor, entityId, id, quote.currentRevision()));
            model.addAttribute("history", quotations.history(actor, entityId, id));
            model.addAttribute("acceptedLines", quotations.acceptedLines(actor, entityId, id));
            model.addAttribute("conversions", quotations.conversions(actor, entityId, id));
            model.addAttribute("proposal", template.endsWith("proposal"));
            model.addAttribute("businessDate", LocalDate.now(clock));
            return template;
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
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

    private List<QuotationLineRequest> parseLines(List<String> codes, List<String> names, List<Long> skuIds,
                                                   List<String> quantities, List<String> units,
                                                   List<String> optionalFlags, List<String> leadDays,
                                                   List<String> unitCosts) {
        int size = skuIds.size();
        if (codes.size() != size || names.size() != size || quantities.size() != size || units.size() != size
                || optionalFlags.size() != size || leadDays.size() != size || unitCosts.size() != size) {
            throw new IllegalArgumentException("Every quote-builder row must include all fields.");
        }
        List<QuotationLineRequest> result = new ArrayList<>();
        for (int index = 0; index < size; index++) {
            if (skuIds.get(index) == null || skuIds.get(index) == 0) {
                continue;
            }
            try {
                result.add(new QuotationLineRequest(codes.get(index), names.get(index), skuIds.get(index),
                        new BigDecimal(quantities.get(index)), units.get(index),
                        parseBoolean(optionalFlags.get(index)), Integer.parseInt(leadDays.get(index)),
                        new BigDecimal(unitCosts.get(index))));
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("Quote row " + (index + 1) + " contains invalid numbers.", ex);
            }
        }
        return List.copyOf(result);
    }

    private static boolean parseBoolean(String value) {
        if ("true".equalsIgnoreCase(value)) {
            return true;
        }
        if ("false".equalsIgnoreCase(value)) {
            return false;
        }
        throw new IllegalArgumentException("Optional flag must be true or false.");
    }

    private static List<Integer> parseIntegers(String values) {
        if (values == null || values.isBlank()) {
            return List.of();
        }
        try {
            return java.util.Arrays.stream(values.split("\\s*,\\s*")).map(Integer::valueOf).toList();
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Optional line numbers must be comma-separated integers.", ex);
        }
    }

    private static List<QuotationConversionLineRequest> parseConversionLines(List<Integer> lineNumbers,
                                                                               List<String> quantities) {
        if (lineNumbers.size() != quantities.size()) {
            throw new IllegalArgumentException("Every conversion line requires a quantity.");
        }
        List<QuotationConversionLineRequest> result = new ArrayList<>();
        for (int index = 0; index < lineNumbers.size(); index++) {
            try {
                result.add(new QuotationConversionLineRequest(lineNumbers.get(index),
                        new BigDecimal(quantities.get(index))));
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("Conversion quantities must be decimal numbers.", ex);
            }
        }
        return List.copyOf(result);
    }

    private Actor actor(HttpSession session) {
        Object selected = session.getAttribute("persona");
        return platform.localActor(selected instanceof String value ? value : "viewer");
    }

    private static long entityId(HttpSession session) {
        Object value = session.getAttribute("entityId");
        return value instanceof Number number ? number.longValue() : 1L;
    }
}
