// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.web;

import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.platform.api.StandalonePrintView;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.receivables.api.ManualInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableCreditLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableDebitLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivablePaymentStatus;
import org.kitchensink.erp.receivables.api.ReceivablesService;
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

/** Provides invoice, payment, statement, dunning, aging and collections operator screens. */
@Controller
public class ReceivablesController {
    private final ReceivablesService receivables;
    private final PlatformService platform;
    private final CrmService crm;
    private final SalesService sales;
    private final PricingService pricing;
    private final Clock clock;

    /** Creates receivables routes using public module APIs only. */
    public ReceivablesController(ReceivablesService receivables, PlatformService platform,
                                 CrmService crm, SalesService sales, PricingService pricing,
                                 @Qualifier("receivablesClock") Clock clock) {
        this.receivables = receivables;
        this.platform = platform;
        this.crm = crm;
        this.sales = sales;
        this.pricing = pricing;
        this.clock = clock;
    }

    /** Invoice list, payment terms, sales billing candidates and manual invoice entry. */
    @GetMapping("/receivables")
    public String home(@RequestParam(defaultValue = "") String text,
                       @RequestParam(required = false) ReceivableInvoiceStatus status,
                       @RequestParam(defaultValue = "0") int page, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            int size = platform.entityPageSize(actor, entityId);
            model.addAttribute("actor", actor);
            model.addAttribute("text", text);
            model.addAttribute("status", status);
            model.addAttribute("page", page);
            model.addAttribute("statuses", ReceivableInvoiceStatus.values());
            model.addAttribute("invoices", receivables.searchInvoices(actor, entityId, text, status, page, size));
            model.addAttribute("paymentTermsDays", receivables.paymentTermsDays(actor, entityId));
            model.addAttribute("billingLines", sales.billingCandidates(actor, entityId, "", 0, 20).entries());
            model.addAttribute("customers", crm.searchAccounts(actor, entityId, "", 0, 100).entries().stream()
                    .filter(account -> account.customerIdentifier() != null
                            && account.mergedIntoAccountId() == null).toList());
            model.addAttribute("taxCategories", pricing.taxCategories(actor, entityId));
            model.addAttribute("businessDate", LocalDate.now(clock.withZone(ZoneOffset.UTC)));
            return "receivables/index";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Saves entity payment terms. */
    @PostMapping("/receivables/settings/terms")
    public String saveTerms(@RequestParam int netDays, HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            receivables.configurePaymentTerms(actor, entityId(session), netDays);
            redirect.addFlashAttribute("message", "Payment terms saved.");
            return "redirect:/receivables";
        });
    }

    /** Creates a sales-sourced draft invoice from one billing candidate line. */
    @PostMapping("/receivables/invoices/sales")
    public String createSalesInvoice(@RequestParam String reference, @RequestParam String sourceKey,
                                     @RequestParam long salesOrderId, @RequestParam int salesOrderLineNumber,
                                     @RequestParam BigDecimal quantity, @RequestParam LocalDate invoiceDate,
                                     @RequestParam(required = false) Long shipmentId,
                                     HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            long id = receivables.createSalesInvoice(actor, entityId(session), reference, sourceKey,
                    salesOrderId, invoiceDate,
                    List.of(new ReceivableInvoiceLineRequest(salesOrderLineNumber, quantity, shipmentId)));
            redirect.addFlashAttribute("message", "Sales invoice draft created.");
            return "redirect:/receivables/invoices/" + id;
        });
    }

    /** Creates a manual draft invoice. */
    @PostMapping("/receivables/invoices/manual")
    public String createManualInvoice(@RequestParam String reference, @RequestParam String sourceKey,
                                      @RequestParam long accountId, @RequestParam String currency,
                                      @RequestParam LocalDate invoiceDate, @RequestParam String countryCode,
                                      @RequestParam String description, @RequestParam BigDecimal quantity,
                                      @RequestParam BigDecimal unitPrice, @RequestParam String taxCategoryCode,
                                      @RequestParam(required = false) Long skuId,
                                      HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            long id = receivables.createManualInvoice(actor, entityId(session), reference, sourceKey,
                    accountId, currency, invoiceDate, countryCode,
                    List.of(new ManualInvoiceLineRequest(skuId, description, quantity, unitPrice,
                            taxCategoryCode)));
            redirect.addFlashAttribute("message", "Manual invoice draft created.");
            return "redirect:/receivables/invoices/" + id;
        });
    }

    /** Creates a pro forma draft invoice. */
    @PostMapping("/receivables/invoices/pro-forma")
    public String createProFormaInvoice(@RequestParam String reference, @RequestParam String sourceKey,
                                        @RequestParam long accountId, @RequestParam String currency,
                                        @RequestParam LocalDate invoiceDate, @RequestParam String countryCode,
                                        @RequestParam String description, @RequestParam BigDecimal quantity,
                                        @RequestParam BigDecimal unitPrice, @RequestParam String taxCategoryCode,
                                        @RequestParam(required = false) Long skuId,
                                        HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            long id = receivables.createProFormaInvoice(actor, entityId(session), reference, sourceKey,
                    accountId, currency, invoiceDate, countryCode,
                    List.of(new ManualInvoiceLineRequest(skuId, description, quantity, unitPrice,
                            taxCategoryCode)));
            redirect.addFlashAttribute("message", "Pro forma invoice draft created.");
            return "redirect:/receivables/invoices/" + id;
        });
    }

    /** Converts a pro forma draft into a normal draft. */
    @PostMapping("/receivables/invoices/{id}/convert-pro-forma")
    public String convertProForma(@PathVariable long id, HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            receivables.convertProForma(actor, entityId(session), id);
            redirect.addFlashAttribute("message", "Pro forma converted to normal draft.");
            return "redirect:/receivables/invoices/" + id;
        });
    }

    /** Invoice detail with post/cancel, posting preview, credit/debit/write-off entry. */
    @GetMapping("/receivables/invoices/{id}")
    public String invoiceDetail(@PathVariable long id, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            var invoice = receivables.invoice(actor, entityId, id);
            model.addAttribute("actor", actor);
            model.addAttribute("invoice", invoice);
            model.addAttribute("history", receivables.invoiceHistory(actor, entityId, id));
            model.addAttribute("businessDate", LocalDate.now(clock.withZone(ZoneOffset.UTC)));
            if (invoice.status() == ReceivableInvoiceStatus.DRAFT) {
                model.addAttribute("postingPreview",
                        receivables.previewInvoicePosting(actor, entityId, id));
            }
            return "receivables/invoice";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Read-only printable invoice layout. */
    @StandalonePrintView
    @GetMapping("/receivables/invoices/{id}/print")
    public String printInvoice(@PathVariable long id, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            model.addAttribute("actor", actor);
            model.addAttribute("invoice", receivables.invoice(actor, entityId, id));
            return "receivables/invoice-print";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Posts a draft invoice. */
    @PostMapping("/receivables/invoices/{id}/post")
    public String postInvoice(@PathVariable long id, HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            receivables.postInvoice(actor, entityId(session), id);
            redirect.addFlashAttribute("message", "Invoice posted.");
            return "redirect:/receivables/invoices/" + id;
        });
    }

    /** Cancels a draft invoice. */
    @PostMapping("/receivables/invoices/{id}/cancel")
    public String cancelInvoice(@PathVariable long id, @RequestParam String reason,
                                HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            receivables.cancelDraft(actor, entityId(session), id, reason);
            redirect.addFlashAttribute("message", "Invoice cancelled.");
            return "redirect:/receivables/invoices/" + id;
        });
    }

    /** Creates a draft credit note against the invoice. */
    @PostMapping("/receivables/invoices/{id}/credits")
    public String createCredit(@PathVariable long id, @RequestParam String reference,
                               @RequestParam String sourceKey, @RequestParam LocalDate creditDate,
                               @RequestParam int invoiceLineNumber, @RequestParam BigDecimal quantity,
                               HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            long creditId = receivables.createCreditNote(actor, entityId(session), reference, sourceKey,
                    id, creditDate, List.of(new ReceivableCreditLineRequest(invoiceLineNumber, quantity)));
            redirect.addFlashAttribute("message", "Credit note draft created.");
            return "redirect:/receivables/credits/" + creditId;
        });
    }

    /** Creates a draft debit note against the invoice. */
    @PostMapping("/receivables/invoices/{id}/debits")
    public String createDebit(@PathVariable long id, @RequestParam String reference,
                              @RequestParam String sourceKey, @RequestParam LocalDate debitDate,
                              @RequestParam int invoiceLineNumber, @RequestParam BigDecimal quantity,
                              HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            long debitId = receivables.createDebitNote(actor, entityId(session), reference, sourceKey,
                    id, debitDate, List.of(new ReceivableDebitLineRequest(invoiceLineNumber, quantity)));
            redirect.addFlashAttribute("message", "Debit note draft created.");
            return "redirect:/receivables/debits/" + debitId;
        });
    }

    /** Writes off part or all of a posted invoice open balance. */
    @PostMapping("/receivables/invoices/{id}/write-offs")
    public String writeOff(@PathVariable long id, @RequestParam String reference,
                           @RequestParam String sourceKey, @RequestParam BigDecimal amount,
                           @RequestParam LocalDate writeOffDate, @RequestParam String reason,
                           HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            receivables.writeOffInvoice(actor, entityId(session), id, reference, sourceKey, amount,
                    writeOffDate, reason);
            redirect.addFlashAttribute("message", "Write-off posted.");
            return "redirect:/receivables/invoices/" + id;
        });
    }

    /** Debit note detail. */
    @GetMapping("/receivables/debits/{id}")
    public String debitDetail(@PathVariable long id, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            model.addAttribute("actor", actor);
            model.addAttribute("debit", receivables.debitNote(actor, entityId, id));
            model.addAttribute("history", receivables.debitHistory(actor, entityId, id));
            return "receivables/debit";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Posts a draft debit note. */
    @PostMapping("/receivables/debits/{id}/post")
    public String postDebit(@PathVariable long id, HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            receivables.postDebitNote(actor, entityId(session), id);
            redirect.addFlashAttribute("message", "Debit note posted.");
            return "redirect:/receivables/debits/" + id;
        });
    }

    /** Credit note detail. */
    @GetMapping("/receivables/credits/{id}")
    public String creditDetail(@PathVariable long id, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            model.addAttribute("actor", actor);
            model.addAttribute("credit", receivables.creditNote(actor, entityId, id));
            model.addAttribute("history", receivables.creditHistory(actor, entityId, id));
            return "receivables/credit";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Posts a draft credit note. */
    @PostMapping("/receivables/credits/{id}/post")
    public String postCredit(@PathVariable long id, HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            receivables.postCreditNote(actor, entityId(session), id);
            redirect.addFlashAttribute("message", "Credit note posted.");
            return "redirect:/receivables/credits/" + id;
        });
    }

    /** Payment list, record and allocate forms. */
    @GetMapping("/receivables/payments")
    public String payments(@RequestParam(defaultValue = "") String text,
                           @RequestParam(required = false) ReceivablePaymentStatus status,
                           @RequestParam(defaultValue = "0") int page, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            int size = platform.entityPageSize(actor, entityId);
            model.addAttribute("actor", actor);
            model.addAttribute("text", text);
            model.addAttribute("status", status);
            model.addAttribute("page", page);
            model.addAttribute("statuses", ReceivablePaymentStatus.values());
            model.addAttribute("payments", receivables.searchPayments(actor, entityId, text, status, page, size));
            model.addAttribute("customers", crm.searchAccounts(actor, entityId, "", 0, 100).entries().stream()
                    .filter(account -> account.customerIdentifier() != null
                            && account.mergedIntoAccountId() == null).toList());
            model.addAttribute("openInvoices", receivables.searchInvoices(actor, entityId, "",
                    ReceivableInvoiceStatus.POSTED, 0, 50).entries().stream()
                    .filter(invoice -> invoice.openBalance().signum() > 0).toList());
            model.addAttribute("businessDate", LocalDate.now(clock.withZone(ZoneOffset.UTC)));
            model.addAttribute("entityCurrency", platform.legalEntity(actor, entityId).currency());
            return "receivables/payments";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Records and posts a customer payment. */
    @PostMapping("/receivables/payments")
    public String recordPayment(@RequestParam String reference, @RequestParam String sourceKey,
                                @RequestParam long accountId, @RequestParam BigDecimal amount,
                                @RequestParam String currency, @RequestParam LocalDate paymentDate,
                                HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            long id = receivables.recordPayment(actor, entityId(session), reference, sourceKey,
                    accountId, amount, currency, paymentDate);
            redirect.addFlashAttribute("message", "Payment recorded.");
            return "redirect:/receivables/payments/" + id;
        });
    }

    /** Payment detail with allocate/refund. */
    @GetMapping("/receivables/payments/{id}")
    public String paymentDetail(@PathVariable long id, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            var payment = receivables.payment(actor, entityId, id);
            model.addAttribute("actor", actor);
            model.addAttribute("payment", payment);
            model.addAttribute("history", receivables.paymentHistory(actor, entityId, id));
            model.addAttribute("openInvoices", receivables.searchInvoices(actor, entityId, "",
                    ReceivableInvoiceStatus.POSTED, 0, 50).entries().stream()
                    .filter(invoice -> invoice.accountId() == payment.accountId()
                            && invoice.openBalance().signum() > 0).toList());
            return "receivables/payment";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Allocates payment remaining to an invoice. */
    @PostMapping("/receivables/payments/{id}/allocate")
    public String allocate(@PathVariable long id, @RequestParam long invoiceId,
                           @RequestParam BigDecimal amount, HttpSession session,
                           RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            receivables.allocatePayment(actor, entityId(session), id, invoiceId, amount);
            redirect.addFlashAttribute("message", "Payment allocated.");
            return "redirect:/receivables/payments/" + id;
        });
    }

    /** Refunds unallocated payment remaining. */
    @PostMapping("/receivables/payments/{id}/refund")
    public String refund(@PathVariable long id, @RequestParam String refundReference,
                         @RequestParam BigDecimal amount,
                         @RequestParam String reason, HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            receivables.refundUnallocated(actor, entityId(session), id, refundReference, amount, reason);
            redirect.addFlashAttribute("message", "Refund recorded.");
            return "redirect:/receivables/payments/" + id;
        });
    }

    /** Aging report. */
    @GetMapping("/receivables/aging")
    public String aging(@RequestParam(required = false) LocalDate asOf, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            LocalDate date = asOf == null ? LocalDate.now(clock.withZone(ZoneOffset.UTC)) : asOf;
            model.addAttribute("actor", actor);
            model.addAttribute("asOf", date);
            model.addAttribute("buckets", receivables.aging(actor, entityId, date));
            return "receivables/aging";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Collections queue of open posted invoices. */
    @GetMapping("/receivables/collections")
    public String collections(@RequestParam(defaultValue = "") String text,
                              @RequestParam(defaultValue = "0") int page,
                              HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            int size = platform.entityPageSize(actor, entityId);
            model.addAttribute("actor", actor);
            model.addAttribute("text", text);
            model.addAttribute("page", page);
            model.addAttribute("queue", receivables.collectionsQueue(actor, entityId, text, page, size));
            return "receivables/collections";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Customer statement form and rendered lines. */
    @GetMapping("/receivables/statements")
    public String statements(@RequestParam(required = false) Long accountId,
                             @RequestParam(required = false) LocalDate from,
                             @RequestParam(required = false) LocalDate to,
                             HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            LocalDate businessDate = LocalDate.now(clock.withZone(ZoneOffset.UTC));
            LocalDate start = from == null ? businessDate.withDayOfYear(1) : from;
            LocalDate end = to == null ? businessDate : to;
            model.addAttribute("actor", actor);
            model.addAttribute("accountId", accountId);
            model.addAttribute("from", start);
            model.addAttribute("to", end);
            model.addAttribute("customers", crm.searchAccounts(actor, entityId, "", 0, 100).entries().stream()
                    .filter(account -> account.customerIdentifier() != null
                            && account.mergedIntoAccountId() == null).toList());
            if (accountId != null) {
                model.addAttribute("statement",
                        receivables.customerStatement(actor, entityId, accountId, start, end));
            }
            return "receivables/statement";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Dunning simulation preview and persisted run entry. */
    @GetMapping("/receivables/dunning")
    public String dunning(@RequestParam(required = false) LocalDate asOf,
                          @RequestParam(required = false) Long runId,
                          HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            LocalDate date = asOf == null ? LocalDate.now(clock.withZone(ZoneOffset.UTC)) : asOf;
            model.addAttribute("actor", actor);
            model.addAttribute("asOf", date);
            model.addAttribute("notices", receivables.simulateDunning(actor, entityId, date));
            model.addAttribute("businessDate", LocalDate.now(clock.withZone(ZoneOffset.UTC)));
            if (runId != null) {
                model.addAttribute("run", receivables.dunningRun(actor, entityId, runId));
            }
            return "receivables/dunning";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Persists a non-posting dunning simulation run. */
    @PostMapping("/receivables/dunning")
    public String runDunning(@RequestParam LocalDate asOf, @RequestParam String sourceKey,
                             HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            long runId = receivables.runDunningSimulation(actor, entityId(session), asOf, sourceKey);
            redirect.addFlashAttribute("message", "Dunning simulation saved.");
            return "redirect:/receivables/dunning?asOf=" + asOf + "&runId=" + runId;
        });
    }

    private String mutate(HttpSession session, RedirectAttributes redirect, Mutator mutator) {
        try {
            return mutator.apply(actor(session));
        } catch (IllegalArgumentException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/receivables";
        } catch (SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/receivables";
        }
    }

    private Actor actor(HttpSession session) {
        Object selected = session.getAttribute("persona");
        return platform.localActor(selected instanceof String value ? value : "viewer");
    }

    private long entityId(HttpSession session) {
        Object value = session.getAttribute("entityId");
        return value instanceof Number number ? number.longValue() : 1L;
    }

    @FunctionalInterface
    private interface Mutator {
        String apply(Actor actor);
    }
}
