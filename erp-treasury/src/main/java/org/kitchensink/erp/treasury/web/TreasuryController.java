// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.treasury.web;

import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.payables.api.PayablePayment;
import org.kitchensink.erp.payables.api.PayablePaymentStatus;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.treasury.api.MatchTarget;
import org.kitchensink.erp.treasury.api.MatchTargetType;
import org.kitchensink.erp.treasury.api.TreasuryService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Provides simulated bank, import, match, transfer, forecast and reconciliation screens. */
@Controller
public class TreasuryController {
    private final TreasuryService treasury;
    private final PayablesService payables;
    private final PlatformService platform;
    private final Clock clock;

    /** Creates treasury routes using public module APIs only. */
    public TreasuryController(TreasuryService treasury, PayablesService payables,
                              PlatformService platform) {
        this.treasury = treasury;
        this.payables = payables;
        this.platform = platform;
        this.clock = Clock.systemUTC();
    }

    /** Bank accounts, import form and navigation. */
    @GetMapping("/treasury")
    public String home(@RequestParam(defaultValue = "") String text,
                       @RequestParam(required = false) Boolean active,
                       @RequestParam(defaultValue = "0") int page,
                       HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            int size = platform.entityPageSize(actor, entityId);
            model.addAttribute("actor", actor);
            model.addAttribute("text", text);
            model.addAttribute("active", active);
            model.addAttribute("page", page);
            model.addAttribute("accounts", treasury.searchBankAccounts(actor, entityId, text, active,
                    page, size));
            model.addAttribute("statements", treasury.searchStatements(actor, entityId, null, "", 0, 10));
            model.addAttribute("businessDate", LocalDate.now(clock.withZone(ZoneOffset.UTC)));
            return "treasury/index";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Creates a simulated bank account. */
    @PostMapping("/treasury/accounts")
    public String createAccount(@RequestParam String code, @RequestParam String name,
                                @RequestParam String currency, @RequestParam String ibanSimulated,
                                HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            long id = treasury.createBankAccount(actor, entityId(session), code, name, currency,
                    ibanSimulated);
            redirect.addFlashAttribute("message", "Bank account created.");
            return "redirect:/treasury/accounts/" + id;
        });
    }

    /** Bank account detail. */
    @GetMapping("/treasury/accounts/{id}")
    public String accountDetail(@PathVariable long id, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            model.addAttribute("actor", actor);
            model.addAttribute("account", treasury.bankAccount(actor, entityId, id));
            model.addAttribute("statements", treasury.searchStatements(actor, entityId, id, "", 0, 20));
            model.addAttribute("businessDate", LocalDate.now(clock.withZone(ZoneOffset.UTC)));
            return "treasury/account";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Activates or deactivates a bank account. */
    @PostMapping("/treasury/accounts/{id}/active")
    public String setActive(@PathVariable long id, @RequestParam boolean active,
                            HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            treasury.setBankAccountActive(actor, entityId(session), id, active);
            redirect.addFlashAttribute("message", "Bank account updated.");
            return "redirect:/treasury/accounts/" + id;
        });
    }

    /** Non-persisting CSV statement preview (ADMIN or VIEWER). */
    @PostMapping("/treasury/statements/preview")
    public String previewStatement(@RequestParam long bankAccountId,
                                   @RequestParam String statementReference,
                                   @RequestParam LocalDate statementDate,
                                   @RequestParam BigDecimal openingBalance,
                                   @RequestParam BigDecimal closingBalance,
                                   @RequestParam String csvContent,
                                   @RequestParam String sourceKey,
                                   HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            var preview = treasury.previewStatementCsv(actor, entityId, bankAccountId,
                    openingBalance, closingBalance, csvContent);
            model.addAttribute("actor", actor);
            model.addAttribute("preview", preview);
            model.addAttribute("bankAccount", treasury.bankAccount(actor, entityId, bankAccountId));
            model.addAttribute("bankAccountId", bankAccountId);
            model.addAttribute("statementReference", statementReference);
            model.addAttribute("statementDate", statementDate);
            model.addAttribute("openingBalance", openingBalance);
            model.addAttribute("closingBalance", closingBalance);
            model.addAttribute("csvContent", csvContent);
            model.addAttribute("sourceKey", sourceKey);
            return "treasury/statement-preview";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Imports a simulated CSV statement. */
    @PostMapping("/treasury/statements")
    public String importStatement(@RequestParam long bankAccountId,
                                  @RequestParam String statementReference,
                                  @RequestParam LocalDate statementDate,
                                  @RequestParam BigDecimal openingBalance,
                                  @RequestParam BigDecimal closingBalance,
                                  @RequestParam String csvContent,
                                  @RequestParam String sourceKey,
                                  HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            long id = treasury.importStatement(actor, entityId(session), bankAccountId,
                    statementReference, statementDate, openingBalance, closingBalance, csvContent,
                    sourceKey);
            redirect.addFlashAttribute("message", "Statement imported.");
            return "redirect:/treasury/statements/" + id;
        });
    }

    /** Statement detail with match suggestions. */
    @GetMapping("/treasury/statements/{id}")
    public String statementDetail(@PathVariable long id, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            var statement = treasury.statement(actor, entityId, id);
            model.addAttribute("actor", actor);
            model.addAttribute("statement", statement);
            if (!statement.lines().isEmpty()) {
                long firstUnmatched = statement.lines().stream()
                        .filter(line -> line.status().name().equals("UNMATCHED")
                                || line.status().name().equals("PARTIALLY_MATCHED"))
                        .map(line -> line.id())
                        .findFirst()
                        .orElse(statement.lines().getFirst().id());
                model.addAttribute("suggestions", treasury.suggestMatches(actor, entityId, firstUnmatched));
                model.addAttribute("focusLineId", firstUnmatched);
            } else {
                model.addAttribute("suggestions", List.of());
            }
            model.addAttribute("targetTypes", MatchTargetType.values());
            return "treasury/statement";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Matches one statement line to one target. */
    @PostMapping("/treasury/statements/{statementId}/lines/{lineId}/match")
    public String matchLine(@PathVariable long statementId, @PathVariable long lineId,
                            @RequestParam MatchTargetType targetType, @RequestParam long targetId,
                            @RequestParam BigDecimal amount, HttpSession session,
                            RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            treasury.matchLines(actor, entityId(session), lineId,
                    List.of(new MatchTarget(targetType, targetId, amount)));
            redirect.addFlashAttribute("message", "Statement line matched.");
            return "redirect:/treasury/statements/" + statementId;
        });
    }

    /** Unmatches a match group. */
    @PostMapping("/treasury/matches/{matchGroupId}/unmatch")
    public String unmatch(@PathVariable long matchGroupId, @RequestParam String reason,
                          @RequestParam long statementId, HttpSession session,
                          RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            treasury.unmatch(actor, entityId(session), matchGroupId, reason);
            redirect.addFlashAttribute("message", "Match group unmatched.");
            return "redirect:/treasury/statements/" + statementId;
        });
    }

    /** Bank charges list and create form. */
    @GetMapping("/treasury/charges")
    public String charges(@RequestParam(defaultValue = "") String text,
                          @RequestParam(defaultValue = "0") int page,
                          HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            int size = platform.entityPageSize(actor, entityId);
            model.addAttribute("actor", actor);
            model.addAttribute("text", text);
            model.addAttribute("page", page);
            model.addAttribute("charges", treasury.searchBankCharges(actor, entityId, text, page, size));
            model.addAttribute("accounts", treasury.searchBankAccounts(actor, entityId, "", true, 0, 50));
            model.addAttribute("businessDate", LocalDate.now(clock.withZone(ZoneOffset.UTC)));
            return "treasury/charges";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Records a manual bank charge. */
    @PostMapping("/treasury/charges")
    public String createCharge(@RequestParam long bankAccountId, @RequestParam String reference,
                               @RequestParam String sourceKey, @RequestParam BigDecimal amount,
                               @RequestParam LocalDate chargeDate, HttpSession session,
                               RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            long id = treasury.recordBankCharge(actor, entityId(session), bankAccountId, reference,
                    sourceKey, amount, chargeDate);
            redirect.addFlashAttribute("message", "Bank charge recorded.");
            return "redirect:/treasury/charges/" + id;
        });
    }

    /** Bank charge detail. */
    @GetMapping("/treasury/charges/{id}")
    public String chargeDetail(@PathVariable long id, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            model.addAttribute("actor", actor);
            model.addAttribute("charge", treasury.bankCharge(actor, entityId(session), id));
            return "treasury/charge";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Payment batches list and create form. */
    @GetMapping("/treasury/batches")
    public String batches(@RequestParam(defaultValue = "") String text,
                          @RequestParam(defaultValue = "0") int page,
                          HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            int size = platform.entityPageSize(actor, entityId);
            model.addAttribute("actor", actor);
            model.addAttribute("text", text);
            model.addAttribute("page", page);
            model.addAttribute("batches",
                    treasury.searchPaymentBatches(actor, entityId, text, page, size));
            model.addAttribute("candidatePayments", candidatePayments(actor, entityId));
            return "treasury/batches";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Creates a settlement reference batch for AP payments. */
    @PostMapping("/treasury/batches")
    public String createBatch(@RequestParam String reference, @RequestParam String sourceKey,
                              @RequestParam(required = false) List<Long> payablePaymentId,
                              @RequestParam(required = false) String payablePaymentIds,
                              HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            List<Long> ids = resolvePaymentIds(payablePaymentId, payablePaymentIds);
            long id = treasury.createPaymentBatch(actor, entityId(session), reference, sourceKey, ids);
            redirect.addFlashAttribute("message", "Payment batch created.");
            return "redirect:/treasury/batches/" + id;
        });
    }

    /** Payment batch detail. */
    @GetMapping("/treasury/batches/{id}")
    public String batchDetail(@PathVariable long id, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            model.addAttribute("actor", actor);
            model.addAttribute("batch", treasury.paymentBatch(actor, entityId(session), id));
            return "treasury/batch";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Transfer form and recent context. */
    @GetMapping("/treasury/transfers")
    public String transfers(HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            model.addAttribute("actor", actor);
            model.addAttribute("accounts", treasury.searchBankAccounts(actor, entityId, "", true, 0, 50));
            model.addAttribute("businessDate", LocalDate.now(clock.withZone(ZoneOffset.UTC)));
            return "treasury/transfers";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** FX / exchange differences report for transfers with non-zero fxDifference. */
    @GetMapping("/treasury/fx-differences")
    public String fxDifferences(HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            model.addAttribute("actor", actor);
            model.addAttribute("transfers", treasury.fxDifferenceTransfers(actor, entityId));
            return "treasury/fx-differences";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Creates a transfer between simulated banks. */
    @PostMapping("/treasury/transfers")
    public String createTransfer(@RequestParam String reference, @RequestParam String sourceKey,
                                 @RequestParam long fromBankAccountId, @RequestParam long toBankAccountId,
                                 @RequestParam BigDecimal fromAmount, @RequestParam BigDecimal toAmount,
                                 @RequestParam BigDecimal functionalFrom,
                                 @RequestParam BigDecimal functionalTo,
                                 @RequestParam LocalDate transferDate,
                                 HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            long id = treasury.createTransfer(actor, entityId(session), reference, sourceKey,
                    fromBankAccountId, toBankAccountId, fromAmount, toAmount, functionalFrom,
                    functionalTo, transferDate);
            redirect.addFlashAttribute("message", "Transfer created.");
            return "redirect:/treasury/transfers/" + id;
        });
    }

    /** Transfer detail. */
    @GetMapping("/treasury/transfers/{id}")
    public String transferDetail(@PathVariable long id, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            model.addAttribute("actor", actor);
            model.addAttribute("transfer", treasury.transfer(actor, entityId(session), id));
            return "treasury/transfer";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Illustrative cash forecast. */
    @GetMapping("/treasury/forecast")
    public String forecast(@RequestParam(required = false) LocalDate from,
                           @RequestParam(defaultValue = "30") int days,
                           HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            LocalDate start = from == null ? LocalDate.now(clock.withZone(ZoneOffset.UTC)) : from;
            model.addAttribute("actor", actor);
            model.addAttribute("forecast", treasury.forecast(actor, entityId, start, days));
            model.addAttribute("from", start);
            model.addAttribute("days", days);
            return "treasury/forecast";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Bank reconciliation report. */
    @GetMapping("/treasury/reconcile")
    public String reconcile(@RequestParam long bankAccountId,
                            @RequestParam(required = false) LocalDate asOf,
                            HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            LocalDate date = asOf == null ? LocalDate.now(clock.withZone(ZoneOffset.UTC)) : asOf;
            model.addAttribute("actor", actor);
            model.addAttribute("report", treasury.reconcileReport(actor, entityId, bankAccountId, date));
            model.addAttribute("accounts", treasury.searchBankAccounts(actor, entityId, "", true, 0, 50));
            model.addAttribute("bankAccountId", bankAccountId);
            model.addAttribute("asOf", date);
            return "treasury/reconcile";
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
            return "redirect:/treasury";
        } catch (SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/treasury";
        }
    }

    private List<PayablePayment> candidatePayments(Actor actor, long entityId) {
        List<PayablePayment> candidates = new ArrayList<>();
        candidates.addAll(payables.searchPayments(actor, entityId, "",
                PayablePaymentStatus.UNALLOCATED, 0, 25).entries());
        candidates.addAll(payables.searchPayments(actor, entityId, "",
                PayablePaymentStatus.PARTIALLY_ALLOCATED, 0, 25).entries());
        return candidates;
    }

    private static List<Long> resolvePaymentIds(List<Long> checkboxIds, String commaSeparated) {
        Set<Long> ids = new LinkedHashSet<>();
        if (checkboxIds != null) {
            for (Long id : checkboxIds) {
                if (id != null) {
                    ids.add(id);
                }
            }
        }
        if (commaSeparated != null && !commaSeparated.isBlank()) {
            for (String part : commaSeparated.split(",")) {
                String trimmed = part.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                try {
                    ids.add(Long.parseLong(trimmed));
                } catch (NumberFormatException ex) {
                    throw new IllegalArgumentException(
                            "payablePaymentIds must be comma-separated numeric IDs.");
                }
            }
        }
        return List.copyOf(ids);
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
