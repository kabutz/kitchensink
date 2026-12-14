// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.web;

import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.payables.api.ExpenseLineRequest;
import org.kitchensink.erp.payables.api.PayableInvoiceLineRequest;
import org.kitchensink.erp.payables.api.PayableInvoiceStatus;
import org.kitchensink.erp.payables.api.PayablePaymentStatus;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.payables.api.PaymentProposalStatus;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Provides supplier invoice, match/approve/post, payment and aging operator screens. */
@Controller
public class PayablesController {
    private final PayablesService payables;
    private final PlatformService platform;
    private final CrmService crm;
    private final PricingService pricing;
    private final ProcurementService procurement;
    private final Clock clock;

    /** Creates payables routes using public module APIs only. */
    public PayablesController(PayablesService payables, PlatformService platform, CrmService crm,
                              PricingService pricing, ProcurementService procurement) {
        this.payables = payables;
        this.platform = platform;
        this.crm = crm;
        this.pricing = pricing;
        this.procurement = procurement;
        // Avoid a second Clock @Bean; procurement injects Clock without a qualifier.
        this.clock = Clock.systemUTC();
    }

    /** Invoice list, settings and supplier invoice capture. */
    @GetMapping("/payables")
    public String home(@RequestParam(defaultValue = "") String text,
                       @RequestParam(required = false) PayableInvoiceStatus status,
                       @RequestParam(defaultValue = "0") int page, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            int size = platform.entityPageSize(actor, entityId);
            model.addAttribute("actor", actor);
            model.addAttribute("text", text);
            model.addAttribute("status", status);
            model.addAttribute("page", page);
            model.addAttribute("statuses", PayableInvoiceStatus.values());
            model.addAttribute("invoices", payables.searchInvoices(actor, entityId, text, status, page, size));
            model.addAttribute("settings", payables.settings(actor, entityId));
            model.addAttribute("suppliers", crm.searchAccounts(actor, entityId, "", 0, 100).entries().stream()
                    .filter(account -> account.supplierIdentifier() != null
                            && account.mergedIntoAccountId() == null).toList());
            model.addAttribute("orders", procurement.searchPurchaseOrders(actor, entityId, "", null, 0, 50)
                    .entries());
            model.addAttribute("taxCategories", pricing.taxCategories(actor, entityId));
            model.addAttribute("businessDate", LocalDate.now(clock.withZone(ZoneOffset.UTC)));
            return "payables/index";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Saves match tolerances and approval limit. */
    @PostMapping("/payables/settings")
    public String saveSettings(@RequestParam BigDecimal quantityTolerancePercent,
                               @RequestParam BigDecimal priceTolerancePercent,
                               @RequestParam BigDecimal approvalLimit,
                               HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            payables.configure(actor, entityId(session), quantityTolerancePercent,
                    priceTolerancePercent, approvalLimit);
            redirect.addFlashAttribute("message", "Payables settings saved.");
            return "redirect:/payables";
        });
    }

    /** Creates a supplier invoice draft for one PO line. */
    @PostMapping("/payables/invoices")
    public String createInvoice(@RequestParam String reference, @RequestParam String sourceKey,
                                @RequestParam long supplierId, @RequestParam long purchaseOrderId,
                                @RequestParam LocalDate invoiceDate,
                                @RequestParam String supplierInvoiceNumber,
                                @RequestParam int purchaseOrderLineNumber,
                                @RequestParam BigDecimal quantity, @RequestParam BigDecimal unitPrice,
                                @RequestParam String taxCategoryCode,
                                @RequestParam(required = false) Long receiptId,
                                @RequestParam(required = false) Integer receiptLineNumber,
                                HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            long id = payables.createSupplierInvoice(actor, entityId(session), reference, sourceKey,
                    supplierId, purchaseOrderId, invoiceDate, supplierInvoiceNumber,
                    List.of(new PayableInvoiceLineRequest(purchaseOrderLineNumber, quantity, unitPrice,
                            taxCategoryCode, receiptId, receiptLineNumber)));
            redirect.addFlashAttribute("message", "Supplier invoice draft created.");
            return "redirect:/payables/invoices/" + id;
        });
    }

    /** Invoice detail with match/approve/post actions. */
    @GetMapping("/payables/invoices/{id}")
    public String invoiceDetail(@PathVariable long id, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            model.addAttribute("actor", actor);
            model.addAttribute("invoice", payables.invoice(actor, entityId, id));
            model.addAttribute("history", payables.invoiceHistory(actor, entityId, id));
            model.addAttribute("schedule", payables.paymentSchedule(actor, entityId, id));
            model.addAttribute("disputes", payables.searchDisputes(actor, entityId, id, null, 0, 50));
            model.addAttribute("businessDate", LocalDate.now(clock.withZone(ZoneOffset.UTC)));
            return "payables/invoice";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Opens a dispute on the invoice. */
    @PostMapping("/payables/invoices/{id}/disputes")
    public String openDispute(@PathVariable long id, @RequestParam String reason,
                              HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            payables.openDispute(actor, entityId(session), id, reason);
            redirect.addFlashAttribute("message", "Dispute opened.");
            return "redirect:/payables/invoices/" + id;
        });
    }

    /** Resolves a dispute. */
    @PostMapping("/payables/disputes/{disputeId}/resolve")
    public String resolveDispute(@PathVariable long disputeId, @RequestParam String resolutionNote,
                                 @RequestParam(defaultValue = "false") boolean clearExceptionToMatched,
                                 @RequestParam long invoiceId, HttpSession session,
                                 RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            payables.resolveDispute(actor, entityId(session), disputeId, resolutionNote,
                    clearExceptionToMatched);
            redirect.addFlashAttribute("message", "Dispute resolved.");
            return "redirect:/payables/invoices/" + invoiceId;
        });
    }

    /** Creates a non-PO expense invoice draft. */
    @PostMapping("/payables/expenses")
    public String createExpense(@RequestParam String reference, @RequestParam String sourceKey,
                                @RequestParam long supplierId, @RequestParam LocalDate invoiceDate,
                                @RequestParam String supplierInvoiceNumber,
                                @RequestParam String currency,
                                @RequestParam(required = false) String expenseAccountMemo,
                                @RequestParam String description, @RequestParam BigDecimal netAmount,
                                @RequestParam String taxCategoryCode,
                                HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            long id = payables.createExpenseInvoice(actor, entityId(session), reference, sourceKey,
                    supplierId, invoiceDate, supplierInvoiceNumber, currency, expenseAccountMemo,
                    List.of(new ExpenseLineRequest(description, netAmount, taxCategoryCode)));
            redirect.addFlashAttribute("message", "Expense invoice draft created.");
            return "redirect:/payables/invoices/" + id;
        });
    }

    /** Runs three-way match. */
    @PostMapping("/payables/invoices/{id}/match")
    public String match(@PathVariable long id, HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            payables.matchInvoice(actor, entityId(session), id);
            redirect.addFlashAttribute("message", "Invoice matched.");
            return "redirect:/payables/invoices/" + id;
        });
    }

    /** Submits for approval. */
    @PostMapping("/payables/invoices/{id}/submit")
    public String submit(@PathVariable long id,
                         @RequestParam(defaultValue = "") String exceptionOverrideReason,
                         HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            payables.submitForApproval(actor, entityId(session), id,
                    exceptionOverrideReason.isBlank() ? null : exceptionOverrideReason);
            redirect.addFlashAttribute("message", "Invoice submitted for approval.");
            return "redirect:/payables/invoices/" + id;
        });
    }

    /** Approves pending invoice. */
    @PostMapping("/payables/invoices/{id}/approve")
    public String approve(@PathVariable long id, @RequestParam String note,
                          HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            payables.approve(actor, entityId(session), id, note);
            redirect.addFlashAttribute("message", "Invoice approved.");
            return "redirect:/payables/invoices/" + id;
        });
    }

    /** Rejects pending invoice. */
    @PostMapping("/payables/invoices/{id}/reject")
    public String reject(@PathVariable long id, @RequestParam String reason,
                         HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            payables.reject(actor, entityId(session), id, reason);
            redirect.addFlashAttribute("message", "Invoice rejected.");
            return "redirect:/payables/invoices/" + id;
        });
    }

    /** Posts approved invoice. */
    @PostMapping("/payables/invoices/{id}/post")
    public String post(@PathVariable long id, HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            payables.postInvoice(actor, entityId(session), id);
            redirect.addFlashAttribute("message", "Invoice posted.");
            return "redirect:/payables/invoices/" + id;
        });
    }

    /** Cancels draft/matched/exception invoice. */
    @PostMapping("/payables/invoices/{id}/cancel")
    public String cancel(@PathVariable long id, @RequestParam String reason,
                         HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            payables.cancelDraft(actor, entityId(session), id, reason);
            redirect.addFlashAttribute("message", "Invoice cancelled.");
            return "redirect:/payables/invoices/" + id;
        });
    }

    /** Creates an educational payment schedule. */
    @PostMapping("/payables/invoices/{id}/schedule")
    public String schedule(@PathVariable long id, @RequestParam int installments,
                           @RequestParam LocalDate firstDueDate, @RequestParam int daysBetween,
                           HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            payables.createPaymentSchedule(actor, entityId(session), id, installments, firstDueDate,
                    daysBetween);
            redirect.addFlashAttribute("message", "Payment schedule saved.");
            return "redirect:/payables/invoices/" + id;
        });
    }

    /** Payments list and capture. */
    @GetMapping("/payables/payments")
    public String payments(@RequestParam(defaultValue = "") String text,
                           @RequestParam(required = false) PayablePaymentStatus status,
                           @RequestParam(defaultValue = "0") int page, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            int size = platform.entityPageSize(actor, entityId);
            model.addAttribute("actor", actor);
            model.addAttribute("text", text);
            model.addAttribute("status", status);
            model.addAttribute("page", page);
            model.addAttribute("statuses", PayablePaymentStatus.values());
            model.addAttribute("payments", payables.searchPayments(actor, entityId, text, status, page, size));
            model.addAttribute("suppliers", crm.searchAccounts(actor, entityId, "", 0, 100).entries().stream()
                    .filter(account -> account.supplierIdentifier() != null
                            && account.mergedIntoAccountId() == null).toList());
            model.addAttribute("openInvoices", payables.searchInvoices(actor, entityId, "",
                    PayableInvoiceStatus.POSTED, 0, 50).entries().stream()
                    .filter(invoice -> invoice.openBalance().signum() > 0).toList());
            model.addAttribute("businessDate", LocalDate.now(clock.withZone(ZoneOffset.UTC)));
            return "payables/payments";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Records a supplier payment. */
    @PostMapping("/payables/payments")
    public String recordPayment(@RequestParam String reference, @RequestParam String sourceKey,
                                @RequestParam long supplierId, @RequestParam BigDecimal amount,
                                @RequestParam String currency, @RequestParam LocalDate paymentDate,
                                HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            long id = payables.recordPayment(actor, entityId(session), reference, sourceKey, supplierId,
                    amount, currency, paymentDate);
            redirect.addFlashAttribute("message", "Payment recorded.");
            return "redirect:/payables/payments/" + id;
        });
    }

    /** Payment detail and allocation. */
    @GetMapping("/payables/payments/{id}")
    public String paymentDetail(@PathVariable long id, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            var payment = payables.payment(actor, entityId, id);
            model.addAttribute("actor", actor);
            model.addAttribute("payment", payment);
            model.addAttribute("history", payables.paymentHistory(actor, entityId, id));
            model.addAttribute("openInvoices", payables.searchInvoices(actor, entityId, "",
                    PayableInvoiceStatus.POSTED, 0, 50).entries().stream()
                    .filter(invoice -> invoice.supplierId() == payment.supplierId()
                            && invoice.openBalance().signum() > 0).toList());
            return "payables/payment";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Allocates payment remaining to an invoice. */
    @PostMapping("/payables/payments/{id}/allocate")
    public String allocate(@PathVariable long id, @RequestParam long invoiceId,
                           @RequestParam BigDecimal amount, HttpSession session,
                           RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            payables.allocatePayment(actor, entityId(session), id, invoiceId, amount);
            redirect.addFlashAttribute("message", "Payment allocated.");
            return "redirect:/payables/payments/" + id;
        });
    }

    /** AP aging buckets. */
    @GetMapping("/payables/aging")
    public String aging(@RequestParam(required = false) LocalDate asOf, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            LocalDate date = asOf == null ? LocalDate.now(clock.withZone(ZoneOffset.UTC)) : asOf;
            model.addAttribute("actor", actor);
            model.addAttribute("asOf", date);
            model.addAttribute("buckets", payables.aging(actor, entityId, date));
            return "payables/aging";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Payment proposal list and create form. */
    @GetMapping("/payables/proposals")
    public String proposals(@RequestParam(defaultValue = "") String text,
                            @RequestParam(required = false) PaymentProposalStatus status,
                            @RequestParam(defaultValue = "0") int page, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            int size = platform.entityPageSize(actor, entityId);
            model.addAttribute("actor", actor);
            model.addAttribute("text", text);
            model.addAttribute("status", status);
            model.addAttribute("page", page);
            model.addAttribute("statuses", PaymentProposalStatus.values());
            model.addAttribute("proposals",
                    payables.searchPaymentProposals(actor, entityId, text, status, page, size));
            model.addAttribute("suppliers", crm.searchAccounts(actor, entityId, "", 0, 100).entries().stream()
                    .filter(account -> account.supplierIdentifier() != null
                            && account.mergedIntoAccountId() == null).toList());
            model.addAttribute("openInvoices", payables.searchInvoices(actor, entityId, "",
                    PayableInvoiceStatus.POSTED, 0, 50).entries().stream()
                    .filter(invoice -> invoice.openBalance().signum() > 0 && !invoice.disputed()).toList());
            model.addAttribute("businessDate", LocalDate.now(clock.withZone(ZoneOffset.UTC)));
            return "payables/proposals";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Creates a draft payment proposal from selected open invoices. */
    @PostMapping("/payables/proposals")
    public String createProposal(@RequestParam String reference, @RequestParam String sourceKey,
                                 @RequestParam LocalDate asOf,
                                 @RequestParam(required = false) Long supplierId,
                                 @RequestParam List<Long> invoiceIds,
                                 HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            long id = payables.createPaymentProposal(actor, entityId(session), reference, sourceKey, asOf,
                    supplierId, invoiceIds);
            redirect.addFlashAttribute("message", "Payment proposal drafted.");
            return "redirect:/payables/proposals/" + id;
        });
    }

    /** Payment proposal detail with execute/cancel. */
    @GetMapping("/payables/proposals/{id}")
    public String proposalDetail(@PathVariable long id, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            model.addAttribute("actor", actor);
            model.addAttribute("proposal", payables.paymentProposal(actor, entityId, id));
            model.addAttribute("businessDate", LocalDate.now(clock.withZone(ZoneOffset.UTC)));
            return "payables/proposal";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Cancels a draft proposal. */
    @PostMapping("/payables/proposals/{id}/cancel")
    public String cancelProposal(@PathVariable long id, HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            payables.cancelPaymentProposal(actor, entityId(session), id);
            redirect.addFlashAttribute("message", "Payment proposal cancelled.");
            return "redirect:/payables/proposals/" + id;
        });
    }

    /** Executes a draft proposal as payment + allocations. */
    @PostMapping("/payables/proposals/{id}/execute")
    public String executeProposal(@PathVariable long id, @RequestParam String paymentReference,
                                  @RequestParam String paymentSourceKey,
                                  @RequestParam LocalDate paymentDate,
                                  HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            long paymentId = payables.executePaymentProposal(actor, entityId(session), id,
                    paymentReference, paymentSourceKey, paymentDate);
            redirect.addFlashAttribute("message", "Payment proposal executed as payment " + paymentId + ".");
            return "redirect:/payables/payments/" + paymentId;
        });
    }

    /** Supplier statement for an inclusive date range. */
    @GetMapping("/payables/statements")
    public String statements(@RequestParam(required = false) Long supplierId,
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
            model.addAttribute("supplierId", supplierId);
            model.addAttribute("from", start);
            model.addAttribute("to", end);
            model.addAttribute("suppliers", crm.searchAccounts(actor, entityId, "", 0, 100).entries().stream()
                    .filter(account -> account.supplierIdentifier() != null
                            && account.mergedIntoAccountId() == null).toList());
            if (supplierId != null) {
                model.addAttribute("statement",
                        payables.supplierStatement(actor, entityId, supplierId, start, end));
            }
            return "payables/statement";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    private String mutate(HttpSession session, RedirectAttributes redirect, Mutator mutator) {
        try {
            return mutator.apply(actor(session));
        } catch (IllegalArgumentException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/payables";
        } catch (SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/payables";
        }
    }

    private Actor actor(HttpSession session) {
        Object selected = session.getAttribute("persona");
        return platform.localActor(selected instanceof String value ? value : "viewer");
    }

    private long entityId(HttpSession session) {
        Object selected = session.getAttribute("entityId");
        if (selected instanceof Number number) {
            return number.longValue();
        }
        return 1L;
    }

    @FunctionalInterface
    private interface Mutator {
        String apply(Actor actor);
    }
}
