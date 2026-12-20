// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.web;

import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.api.JournalPostingRequest;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.accounting.api.PeriodCloseChecklist;
import org.kitchensink.erp.accounting.api.PostingBatch;
import org.kitchensink.erp.accounting.api.PostingBatchRequest;
import org.kitchensink.erp.accounting.internal.AccountingCsv;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.http.HttpStatus;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Provides local chart, journal, close, accrual and statement workflows. */
@Controller
public class AccountingController {
    private final AccountingService accounting;
    private final PlatformService platform;

    /** Creates the accounting operator routes. */
    public AccountingController(AccountingService accounting, PlatformService platform) {
        this.accounting = accounting;
        this.platform = platform;
    }

    /** Shows chart of accounts, cost centers and a searchable journal directory. */
    @GetMapping("/accounting")
    public String home(@RequestParam(defaultValue = "") String text,
                       @RequestParam(required = false) JournalStatus status,
                       @RequestParam(defaultValue = "0") int page,
                       @RequestParam(defaultValue = "") String accountText,
                       @RequestParam(required = false) AccountType accountType,
                       @RequestParam(defaultValue = "false") boolean activeAccountsOnly,
                       @RequestParam(defaultValue = "0") int accountPage,
                       @RequestParam(defaultValue = "") String batchText,
                       @RequestParam(defaultValue = "0") int batchPage,
                       HttpSession session, Model model) {
        Actor actor = actor(session);
        long entityId = entityId(session);
        try {
            model.addAttribute("actor", actor);
            model.addAttribute("entityId", entityId);
            model.addAttribute("text", text);
            model.addAttribute("status", status);
            model.addAttribute("page", page);
            model.addAttribute("statuses", JournalStatus.values());
            model.addAttribute("accountTypes", AccountType.values());
            model.addAttribute("accountText", accountText);
            model.addAttribute("accountType", accountType);
            model.addAttribute("activeAccountsOnly", activeAccountsOnly);
            model.addAttribute("accountPage", accountPage);
            model.addAttribute("batchText", batchText);
            model.addAttribute("batchPage", batchPage);
            model.addAttribute("postingBatches",
                    accounting.searchPostingBatches(actor, entityId, batchText, batchPage, 20));
            model.addAttribute("accounts", accounting.accounts(actor, entityId, false));
            model.addAttribute("accountResults", accounting.searchAccounts(actor, entityId, accountText,
                    accountType, activeAccountsOnly, accountPage, 20));
            model.addAttribute("costCenters", accounting.costCenters(actor, entityId));
            model.addAttribute("accountMappings", accounting.accountMappings(actor, entityId));
            model.addAttribute("accountRoles", AccountRole.values());
            model.addAttribute("journals", accounting.searchJournals(actor, entityId, text, status, page, 20));
            model.addAttribute("periods", platform.fiscalPeriods(actor, entityId));
            Set<Long> closedPeriodIds = new HashSet<>();
            accounting.periodCloses(actor, entityId).stream().filter(close -> close.closed())
                    .map(close -> close.fiscalPeriodId()).forEach(closedPeriodIds::add);
            model.addAttribute("closedPeriodIds", closedPeriodIds);
            return "accounting/index";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Shows one journal with its immutable account snapshots and lifecycle. */
    @GetMapping("/accounting/journal/{id}")
    public String journal(@PathVariable long id, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            model.addAttribute("journal", accounting.journal(actor, entityId, id));
            model.addAttribute("history", accounting.journalHistory(actor, entityId, id));
            return "accounting/journal";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }

    }

    /** Shows a posted batch and links to its immutable journal entries. */
    @GetMapping("/accounting/batch/{id}")
    public String postingBatch(@PathVariable long id, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            PostingBatch batch = accounting.postingBatch(actor, entityId, id);
            model.addAttribute("batch", batch);
            model.addAttribute("journals", batch.journalIds().stream()
                    .map(journalId -> accounting.journal(actor, entityId, journalId)).toList());
            return "accounting/batch";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Shows Accounting journals for one exact source key and states when owner detail is unavailable. */
    @GetMapping("/accounting/source-journals")
    public String sourceJournals(@RequestParam String sourceType, @RequestParam String sourceReference,
                                 @RequestParam(defaultValue = "0") int page,
                                 HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            model.addAttribute("drilldown", accounting.sourceJournals(
                    actor, entityId, sourceType, sourceReference, page, 20));
            model.addAttribute("page", page);
            model.addAttribute("actor", actor);
            return "accounting/source-journals";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }


    /** Creates a chart-of-accounts entry. */
    @PostMapping("/accounting/accounts")
    public String createAccount(@RequestParam String code, @RequestParam String name,
                                @RequestParam AccountType type, @RequestParam(required = false) Long parentId,
                                HttpSession session, RedirectAttributes redirect) {
        return update(() -> accounting.createAccount(actor(session), entityId(session), code, name, type, parentId),
                "Ledger account created.", redirect, "/accounting");
    }

    /** Maps a posting role to an active ledger account for the selected entity. */
    @PostMapping("/accounting/mappings")
    public String mapAccount(@RequestParam AccountRole role, @RequestParam long accountId,
                             HttpSession session, RedirectAttributes redirect) {
        return update(() -> accounting.mapAccount(actor(session), entityId(session), role, accountId),
                "Account mapping saved.", redirect, "/accounting");
    }

    /** Clears a posting-role mapping so consumers fail closed until remapped. */
    @PostMapping("/accounting/mappings/{role}/clear")
    public String clearMapping(@PathVariable AccountRole role, HttpSession session,
                               RedirectAttributes redirect) {
        return update(() -> accounting.clearAccountMapping(actor(session), entityId(session), role),
                "Account mapping cleared.", redirect, "/accounting");
    }

    /** Changes account availability for new journals without changing historic snapshots. */
    @PostMapping("/accounting/accounts/{id}/active")
    public String setAccountActive(@PathVariable long id, @RequestParam boolean active,
                                   HttpSession session, RedirectAttributes redirect) {
        return update(() -> accounting.setAccountActive(actor(session), entityId(session), id, active),
                "Account availability updated.", redirect, "/accounting");
    }

    /** Creates an optional journal dimension. */
    @PostMapping("/accounting/cost-centers")
    public String createCostCenter(@RequestParam String code, @RequestParam String name,
                                   HttpSession session, RedirectAttributes redirect) {
        return update(() -> accounting.createCostCenter(actor(session), entityId(session), code, name),
                "Cost center created.", redirect, "/accounting");
    }

    /** Changes a cost center's availability for future journal lines. */
    @PostMapping("/accounting/cost-centers/{id}/active")
    public String setCostCenterActive(@PathVariable long id, @RequestParam boolean active,
                                      HttpSession session, RedirectAttributes redirect) {
        return update(() -> accounting.setCostCenterActive(actor(session), entityId(session), id, active),
                "Cost center availability updated.", redirect, "/accounting");
    }

    /** Creates a balanced journal draft from line tuples (account:debit:credit:memo). */
    @PostMapping("/accounting/journals")
    public String createJournal(@RequestParam String reference, @RequestParam String sourceType,
                                @RequestParam String sourceReference, @RequestParam LocalDate date,
                                @RequestParam String description, @RequestParam String lines,
                                HttpSession session, RedirectAttributes redirect) {
        Actor actor = actor(session);
        long entityId = entityId(session);
        try {
            long id = accounting.createDraft(actor, entityId, reference, sourceType, sourceReference,
                    date, description, parseLines(lines));
            redirect.addFlashAttribute("message", "Journal draft created.");
            return "redirect:/accounting/journal/" + id;
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/accounting";
        }
    }

    /** Atomically posts an operator-submitted batch of balanced journals. */
    @PostMapping("/accounting/batches")
    public String createPostingBatch(@RequestParam String reference, @RequestParam String sourceType,
                                     @RequestParam String sourceReference, @RequestParam LocalDate date,
                                     @RequestParam String description, @RequestParam String journals,
                                     HttpSession session, RedirectAttributes redirect) {
        try {
            PostingBatch batch = accounting.postBalancedBatch(actor(session), entityId(session),
                    new PostingBatchRequest(reference, sourceType, sourceReference, date, description,
                            parsePostingJournals(journals)));
            redirect.addFlashAttribute("message", "Posting batch committed atomically.");
            return "redirect:/accounting/batch/" + batch.id();
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/accounting";
        }
    }

    /** Posts an editable journal after the accounting and platform period checks. */
    @PostMapping("/accounting/journals/{id}/post")
    public String postJournal(@PathVariable long id, HttpSession session, RedirectAttributes redirect) {
        return update(() -> accounting.postDraft(actor(session), entityId(session), id),
                "Journal posted.", redirect, "/accounting/journal/" + id);
    }

    /** Cancels an unposted journal draft. */
    @PostMapping("/accounting/journals/{id}/cancel")
    public String cancelJournal(@PathVariable long id, @RequestParam String reason,
                                HttpSession session, RedirectAttributes redirect) {
        return update(() -> accounting.cancelDraft(actor(session), entityId(session), id, reason),
                "Journal draft cancelled.", redirect, "/accounting/journal/" + id);
    }

    /** Creates and posts an exact reversal of an immutable posted journal. */
    @PostMapping("/accounting/journals/{id}/reverse")
    public String reverseJournal(@PathVariable long id, @RequestParam String reference,
                                 @RequestParam LocalDate date, @RequestParam String reason,
                                 HttpSession session, RedirectAttributes redirect) {
        try {
            long reversalId = accounting.reverseJournal(actor(session), entityId(session), id, reference, date, reason);
            redirect.addFlashAttribute("message", "Reversal posted.");
            return "redirect:/accounting/journal/" + reversalId;
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/accounting/journal/" + id;
        }
    }

    /** Presents reconciliable trial balance, income statement and balance sheet views. */
    @GetMapping("/accounting/reports")
    public String reports(@RequestParam(required = false) LocalDate startsOn,
                          @RequestParam(required = false) LocalDate endsOn,
                          HttpSession session, Model model) {
        Actor actor = actor(session);
        long entityId = entityId(session);
        LocalDate asOf = endsOn == null ? LocalDate.now() : endsOn;
        LocalDate starts = startsOn == null ? asOf.withDayOfMonth(1) : startsOn;
        try {
            model.addAttribute("startsOn", starts);
            model.addAttribute("endsOn", asOf);
            model.addAttribute("trialBalance", accounting.trialBalance(actor, entityId, asOf));
            model.addAttribute("profitAndLoss", accounting.profitAndLoss(actor, entityId, starts, asOf));
            model.addAttribute("balanceSheet", accounting.balanceSheet(actor, entityId, asOf));
            model.addAttribute("periodCloses", accounting.periodCloses(actor, entityId));
            return "accounting/reports";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /**
     * Downloads the selected report using the same authorized entity and date filters as the page.
     * @param report trial-balance, profit-and-loss or balance-sheet
     * @param startsOn inclusive P&amp;L start, defaulting to the cutoff month's first day
     * @param endsOn inclusive cutoff, defaulting to today as on the report page
     * @param session local persona and selected entity
     * @return UTF-8 CSV attachment over the existing live report results
     */
    @GetMapping("/accounting/reports.csv")
    public ResponseEntity<String> exportReport(@RequestParam String report,
                                               @RequestParam(required = false) LocalDate startsOn,
                                               @RequestParam(required = false) LocalDate endsOn,
                                               HttpSession session) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            LocalDate end = endsOn == null ? LocalDate.now() : endsOn;
            LocalDate start = startsOn == null ? end.withDayOfMonth(1) : startsOn;
            if (start.isAfter(end)) {
                throw new IllegalArgumentException("Report start must not follow its end.");
            }
            String csv = switch (report) {
                case "trial-balance" -> AccountingCsv.trialBalance(entityId,
                        platform.legalEntity(actor, entityId).currency(), end,
                        accounting.trialBalance(actor, entityId, end));
                case "profit-and-loss" -> AccountingCsv.statement(
                        accounting.profitAndLoss(actor, entityId, start, end), false);
                case "balance-sheet" -> AccountingCsv.statement(
                        accounting.balanceSheet(actor, entityId, end), true);
                default -> throw new IllegalArgumentException("Unknown accounting report.");
            };
            return ResponseEntity.ok().contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                    .cacheControl(CacheControl.noStore())
                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                            .filename(report + "-" + entityId + "-" + end + ".csv").build().toString())
                    .body(csv);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Starts a new multi-entity reporting-only consolidation worksheet. */
    @GetMapping("/accounting/consolidation")
    public String consolidation(HttpSession session, Model model) {
        try {
            model.addAttribute("entities", platform.legalEntities(actor(session)));
            model.addAttribute("actor", actor(session));
            return "accounting/consolidation";
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Captures a dated translated trial-balance snapshot for selected legal entities. */
    @PostMapping("/accounting/consolidation")
    public String createConsolidation(@RequestParam String entityIds, @RequestParam String groupCurrency,
                                      @RequestParam LocalDate asOf, @RequestParam(defaultValue = "") String rates,
                                      HttpSession session, RedirectAttributes redirect) {
        try {
            long ownerEntityId = entityId(session);
            long worksheetId = accounting.createConsolidationWorksheet(actor(session), ownerEntityId,
                    parseIds(entityIds), groupCurrency, asOf, parseRates(rates));
            redirect.addFlashAttribute("message", "Consolidation snapshot created.");
            return "redirect:/accounting/consolidation/" + worksheetId;
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/accounting/consolidation";
        }
    }

    /** Shows a worksheet snapshot and any non-posting eliminations. */
    @GetMapping("/accounting/consolidation/{id}")
    public String consolidationWorksheet(@PathVariable long id, HttpSession session, Model model) {
        try {
            model.addAttribute("worksheet", accounting.consolidationWorksheet(actor(session), entityId(session), id));
            model.addAttribute("actor", actor(session));
            return "accounting/consolidation-detail";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Adds a balanced elimination pair without posting into any ledger. */
    @PostMapping("/accounting/consolidation/{id}/eliminations")
    public String addElimination(@PathVariable long id, @RequestParam String debitAccountCode,
                                 @RequestParam String creditAccountCode, @RequestParam BigDecimal amount,
                                 @RequestParam String memo, HttpSession session, RedirectAttributes redirect) {
        return update(() -> accounting.addEliminationPair(actor(session), entityId(session), id,
                        debitAccountCode, creditAccountCode, amount, memo),
                "Non-posting elimination pair added.", redirect, "/accounting/consolidation/" + id);
    }

    /** Closes the accounting overlay for a platform fiscal period. */
    @PostMapping("/accounting/periods/{id}/close")
    public String closePeriod(@PathVariable long id, @RequestParam String reason,
                              HttpSession session, RedirectAttributes redirect) {
        return update(() -> accounting.closePeriod(actor(session), entityId(session), id, reason),
                "Accounting period closed.", redirect, "/accounting");
    }

    /** Shows a read-only Accounting checklist without adding a close command. */
    @GetMapping("/accounting/periods/{id}/checklist")
    public String periodCloseChecklist(@PathVariable long id,
                                       @RequestParam(defaultValue = "0") int page,
                                       HttpSession session, Model model) {
        if (page < 0 || page > 1000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid checklist page.");
        }
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            PeriodCloseChecklist checklist = accounting.periodCloseChecklist(actor, entityId, id, page, 20);
            model.addAttribute("checklist", checklist);
            model.addAttribute("checklistPage", page);
            model.addAttribute("actor", actor);
            return "accounting/close-checklist";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }


    /** Reopens the accounting overlay without changing the platform-owned period. */
    @PostMapping("/accounting/periods/{id}/reopen")
    public String reopenPeriod(@PathVariable long id, @RequestParam String reason,
                               HttpSession session, RedirectAttributes redirect) {
        return update(() -> accounting.reopenPeriod(actor(session), entityId(session), id, reason),
                "Accounting period reopened.", redirect, "/accounting");
    }

    /** Lists recurring accrual templates and creates the next scheduled draft. */
    @GetMapping("/accounting/accruals")
    public String accruals(HttpSession session, Model model) {
        try {
            model.addAttribute("accounts", accounting.accounts(actor(session), entityId(session), true));
            model.addAttribute("accruals", accounting.recurringAccruals(actor(session), entityId(session)));
            model.addAttribute("actor", actor(session));
            return "accounting/accruals";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Creates an accrual schedule. */
    @PostMapping("/accounting/accruals")
    public String createAccrual(@RequestParam String code, @RequestParam String description,
                                @RequestParam long debitAccountId, @RequestParam long creditAccountId,
                                @RequestParam BigDecimal amount, @RequestParam int intervalMonths,
                                @RequestParam LocalDate firstDate, HttpSession session,
                                RedirectAttributes redirect) {
        return update(() -> accounting.createRecurringAccrual(actor(session), entityId(session), code,
                description, debitAccountId, creditAccountId, amount, intervalMonths, firstDate),
                "Recurring accrual schedule created.", redirect, "/accounting/accruals");
    }

    /** Generates a scheduled accrual as an editable draft journal. */
    @PostMapping("/accounting/accruals/{id}/generate")
    public String generateAccrual(@PathVariable long id, HttpSession session, RedirectAttributes redirect) {
        try {
            long journalId = accounting.generateRecurringAccrual(actor(session), entityId(session), id);
            redirect.addFlashAttribute("message", "Accrual draft generated.");
            return "redirect:/accounting/journal/" + journalId;
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/accounting/accruals";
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

    private Actor actor(HttpSession session) {
        Object selected = session.getAttribute("persona");
        return platform.localActor(selected instanceof String value ? value : "viewer");
    }

    private static long entityId(HttpSession session) {
        Object value = session.getAttribute("entityId");
        return value instanceof Number number ? number.longValue() : 1L;
    }

    private static List<JournalLineRequest> parseLines(String encoded) {
        List<JournalLineRequest> result = new ArrayList<>();
        for (String part : encoded.split(";", -1)) {
            String[] fields = part.strip().split(":", 4);
            if (fields.length != 4) {
                throw new IllegalArgumentException("Journal lines use account:debit:credit:memo tuples separated by semicolons.");
            }
            try {
                result.add(new JournalLineRequest(Long.parseLong(fields[0].strip()),
                        new BigDecimal(fields[1].strip()), new BigDecimal(fields[2].strip()), null, fields[3].strip()));
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("Journal account and amounts must be numeric.", ex);
            }
        }
        return result;
    }

    private static List<JournalPostingRequest> parsePostingJournals(String encoded) {
        List<JournalPostingRequest> result = new ArrayList<>();
        for (String journalText : encoded.split("\\R")) {
            if (journalText.isBlank()) {
                continue;
            }
            String[] fields = journalText.strip().split("\\|", 5);
            if (fields.length != 5) {
                throw new IllegalArgumentException("Batch journals use reference|source type|source reference|"
                        + "description|lines, one journal per line.");
            }
            result.add(new JournalPostingRequest(fields[0].strip(), fields[1].strip(), fields[2].strip(),
                    fields[3].strip(), parseLines(fields[4].strip())));
        }
        return result;
    }

    private static List<Long> parseIds(String encoded) {
        try {
            return java.util.Arrays.stream(encoded.split(",", -1)).map(String::strip)
                    .map(Long::valueOf).toList();
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Entity identifiers must be comma-separated whole numbers.", ex);
        }
    }

    private static Map<Long, BigDecimal> parseRates(String encoded) {
        Map<Long, BigDecimal> result = new HashMap<>();
        if (encoded.isBlank()) {
            return Map.of();
        }
        for (String part : encoded.split(";", -1)) {
            String[] fields = part.strip().split("=", -1);
            if (fields.length != 2) {
                throw new IllegalArgumentException("Conversion rates use entity-id=rate pairs separated by semicolons.");
            }
            try {
                if (result.put(Long.parseLong(fields[0].strip()), new BigDecimal(fields[1].strip())) != null) {
                    throw new IllegalArgumentException("Specify each entity conversion rate only once.");
                }
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("Conversion rates require whole entity IDs and decimal values.", ex);
            }
        }
        return Map.copyOf(result);
    }
}
