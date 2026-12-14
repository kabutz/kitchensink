// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.web;

import jakarta.servlet.http.HttpSession;
import java.util.ArrayList;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.AddressType;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmAccount;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.crm.api.CrmWorkflowService;
import org.kitchensink.erp.foundation.api.Actor;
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

/** Serves the first CRM account, contact, address and merge-preview workflows. */
@Controller
public class CrmController {
    private final CrmService crm;
    private final PlatformService platform;
    private final CrmWorkflowService workflows;

    /**
     * Creates the controller.
     * @param crm CRM use cases
     * @param platform local persona and entity services
     * @param workflows credit-history, territory and account-note use cases
     */
    public CrmController(CrmService crm, PlatformService platform, CrmWorkflowService workflows) {
        this.crm = crm;
        this.platform = platform;
        this.workflows = workflows;
    }

    /**
     * Searches entity-scoped accounts and offers account creation to administrators.
     * @param text literal search text
     * @param page zero-based page
     * @param session local persona and entity selection
     * @param model view model
     * @return account directory
     */
    @GetMapping("/crm/accounts")
    public String accounts(@RequestParam(defaultValue = "") String text,
                           @RequestParam(defaultValue = "0") int page,
                           HttpSession session, Model model) {
        Actor actor = actor(session);
        long entityId = selectedEntityId(session);
        try {
            var result = crm.searchAccounts(actor, entityId, text, page, 20);
            model.addAttribute("actor", actor);
            model.addAttribute("entityId", entityId);
            model.addAttribute("text", text);
            model.addAttribute("page", page);
            model.addAttribute("result", result);
            model.addAttribute("accountTypes", AccountType.values());
            return "crm/accounts";
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }
    }

    /**
     * Shows the account 360 slice: hierarchy, credit/consent, contacts and address history.
     * @param id account ID
     * @param notePage zero-based note page
     * @param session local persona and entity selection
     * @param model view model
     * @return account detail
     */
    @GetMapping("/crm/accounts/{id}")
    public String account(@PathVariable long id, @RequestParam(defaultValue = "0") int notePage,
                          HttpSession session, Model model) {
        Actor actor = actor(session);
        long entityId = selectedEntityId(session);
        try {
            CrmAccount account = crm.account(actor, entityId, id);
            model.addAttribute("actor", actor);
            model.addAttribute("account", account);
            model.addAttribute("contacts", crm.contacts(actor, entityId, id));
            var addresses = crm.addresses(actor, entityId, id);
            model.addAttribute("addresses", addresses);
            model.addAttribute("addressHistory", addresses.stream().collect(java.util.stream.Collectors.toMap(
                    address -> address.id(), address -> crm.addressHistory(actor, entityId, id, address.id()))));
            model.addAttribute("duplicates", account.mergedIntoAccountId() == null
                    ? crm.potentialDuplicates(actor, entityId, id) : java.util.List.of());
            model.addAttribute("creditStatuses", CreditStatus.values());
            model.addAttribute("creditHistory", workflows.creditHistory(actor, entityId, id));
            model.addAttribute("addressTypes", AddressType.values());
            model.addAttribute("territory", workflows.accountTerritory(actor, entityId, id));
            model.addAttribute("territoryHistory", workflows.territoryAssignmentHistory(actor, entityId, id));
            model.addAttribute("territories",
                    workflows.searchTerritories(actor, entityId, "", true, 0, 100).entries());
            model.addAttribute("notes", workflows.accountNotes(actor, entityId, id, "", notePage, 10));
            model.addAttribute("notePage", notePage);
            var parents = new ArrayList<>(crm.searchAccounts(actor, entityId, "", 0, 100).entries().stream()
                    .filter(candidate -> candidate.id() != id && candidate.mergedIntoAccountId() == null).toList());
            if (account.parentAccountId() != null
                    && parents.stream().noneMatch(parent -> parent.id() == account.parentAccountId())) {
                parents.add(crm.account(actor, entityId, account.parentAccountId()));
            }
            model.addAttribute("candidateParents", parents);
            return "crm/account";
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage(), ex);
        }
    }

    /**
     * Creates an account.
     * @param reference stable reference
     * @param name display name
     * @param type organization or person
     * @param parentAccountId optional parent ID
     * @param customerIdentifier optional customer ID
     * @param supplierIdentifier optional supplier ID
     * @param session local actor and entity
     * @param redirect flash messages
     * @return redirect to the created account or directory
     */
    @PostMapping("/crm/accounts/create")
    public String createAccount(@RequestParam String reference, @RequestParam String name,
                                @RequestParam AccountType type,
                                @RequestParam(defaultValue = "") String parentAccountId,
                                @RequestParam(defaultValue = "") String customerIdentifier,
                                @RequestParam(defaultValue = "") String supplierIdentifier,
                                HttpSession session, RedirectAttributes redirect) {
        try {
            long id = crm.createAccount(actor(session), selectedEntityId(session), reference, name, type,
                    optionalId(parentAccountId), customerIdentifier, supplierIdentifier);
            redirect.addFlashAttribute("message", "CRM account created.");
            return "redirect:/crm/accounts/" + id;
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/crm/accounts";
        }
    }

    /** Renames an account and redirects with a user-visible result. */
    @PostMapping("/crm/accounts/rename")
    public String renameAccount(@RequestParam long id, @RequestParam String name,
                                HttpSession session, RedirectAttributes redirect) {
        return runUpdate(() -> crm.renameAccount(actor(session), selectedEntityId(session), id, name),
                "/crm/accounts/" + id, "Account name updated.", redirect);
    }

    /** Changes an account's parent and redirects with a user-visible result. */
    @PostMapping("/crm/accounts/parent")
    public String accountParent(@RequestParam long id,
                                @RequestParam(defaultValue = "") String parentAccountId,
                                HttpSession session, RedirectAttributes redirect) {
        return runUpdate(() -> crm.setAccountParent(actor(session), selectedEntityId(session), id,
                        optionalId(parentAccountId)),
                "/crm/accounts/" + id, "Account hierarchy updated.", redirect);
    }

    /** Changes the illustrative account credit state. */
    @PostMapping("/crm/accounts/credit")
    public String accountCredit(@RequestParam long id, @RequestParam CreditStatus status,
                                HttpSession session, RedirectAttributes redirect) {
        return runUpdate(() -> crm.setCreditStatus(actor(session), selectedEntityId(session), id, status),
                "/crm/accounts/" + id, "Credit status updated.", redirect);
    }

    /** Records an account marketing-consent decision. */
    @PostMapping("/crm/accounts/consent")
    public String accountConsent(@RequestParam long id, @RequestParam boolean allowed,
                                 HttpSession session, RedirectAttributes redirect) {
        return runUpdate(() -> crm.setAccountMarketingConsent(actor(session), selectedEntityId(session), id, allowed),
                "/crm/accounts/" + id, "Account consent updated.", redirect);
    }

    /** Creates a contact record without sending communication. */
    @PostMapping("/crm/contacts/create")
    public String createContact(@RequestParam long accountId, @RequestParam String name,
                                @RequestParam(defaultValue = "") String title,
                                @RequestParam(defaultValue = "") String email,
                                @RequestParam(defaultValue = "") String phone,
                                @RequestParam(defaultValue = "false") boolean marketingConsent,
                                HttpSession session, RedirectAttributes redirect) {
        return runUpdate(() -> crm.createContact(actor(session), selectedEntityId(session), accountId,
                        name, title, email, phone, marketingConsent),
                "/crm/accounts/" + accountId, "Contact added; no communication was sent.", redirect);
    }

    /** Edits contact details without changing its consent state or sending communication. */
    @PostMapping("/crm/contacts/update")
    public String updateContact(@RequestParam long accountId, @RequestParam long contactId,
                                @RequestParam String name, @RequestParam(defaultValue = "") String title,
                                @RequestParam(defaultValue = "") String email,
                                @RequestParam(defaultValue = "") String phone,
                                HttpSession session, RedirectAttributes redirect) {
        return runUpdate(() -> crm.updateContact(actor(session), selectedEntityId(session), accountId,
                        contactId, name, title, email, phone),
                "/crm/accounts/" + accountId, "Contact updated; no communication was sent.", redirect);
    }

    /** Changes contact consent without sending communication. */
    @PostMapping("/crm/contacts/consent")
    public String contactConsent(@RequestParam long accountId, @RequestParam long contactId,
                                 @RequestParam boolean allowed, HttpSession session,
                                 RedirectAttributes redirect) {
        return runUpdate(() -> crm.setContactMarketingConsent(actor(session), selectedEntityId(session),
                        accountId, contactId, allowed),
                "/crm/accounts/" + accountId, "Contact consent updated.", redirect);
    }

    /** Creates a billing, shipping or other address. */
    @PostMapping("/crm/addresses/create")
    public String createAddress(@RequestParam long accountId, @RequestParam AddressType type,
                                @RequestParam String line1, @RequestParam(defaultValue = "") String line2,
                                @RequestParam String city, @RequestParam(defaultValue = "") String region,
                                @RequestParam String postalCode, @RequestParam String countryCode,
                                HttpSession session, RedirectAttributes redirect) {
        return runUpdate(() -> crm.createAddress(actor(session), selectedEntityId(session), accountId, type,
                        line1, line2, city, region, postalCode, countryCode),
                "/crm/accounts/" + accountId, "Address added.", redirect);
    }

    /** Revises an address while retaining its previous values. */
    @PostMapping("/crm/addresses/update")
    public String updateAddress(@RequestParam long accountId, @RequestParam long addressId,
                                @RequestParam AddressType type, @RequestParam String line1,
                                @RequestParam(defaultValue = "") String line2, @RequestParam String city,
                                @RequestParam(defaultValue = "") String region,
                                @RequestParam String postalCode, @RequestParam String countryCode,
                                HttpSession session, RedirectAttributes redirect) {
        return runUpdate(() -> crm.updateAddress(actor(session), selectedEntityId(session), accountId,
                        addressId, type, line1, line2, city, region, postalCode, countryCode),
                "/crm/accounts/" + accountId, "Address updated; its previous values were retained.", redirect);
    }

    /**
     * Previews a proposed merge without changing records.
     * @param sourceId duplicate/source account
     * @param targetId account to retain
     * @param session local actor and entity
     * @param model view model
     * @return merge preview
     */
    @GetMapping("/crm/accounts/merge-preview")
    public String mergePreview(@RequestParam long sourceId, @RequestParam long targetId,
                               HttpSession session, Model model) {
        Actor actor = actor(session);
        long entityId = selectedEntityId(session);
        try {
            model.addAttribute("actor", actor);
            model.addAttribute("source", crm.account(actor, entityId, sourceId));
            model.addAttribute("target", crm.account(actor, entityId, targetId));
            model.addAttribute("contactCount", crm.contacts(actor, entityId, sourceId).size());
            model.addAttribute("addressCount", crm.addresses(actor, entityId, sourceId).size());
            model.addAttribute("childCount", crm.searchAccounts(actor, entityId, "", 0, 100).entries().stream()
                    .filter(account -> account.parentAccountId() != null && account.parentAccountId() == sourceId).count());
            return "crm/merge-preview";
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }
    }

    /** Applies a merge only after the user explicitly confirms the preview. */
    @PostMapping("/crm/accounts/merge")
    public String mergeAccounts(@RequestParam long sourceId, @RequestParam long targetId,
                                @RequestParam(defaultValue = "false") boolean confirm,
                                HttpSession session, RedirectAttributes redirect) {
        String path = "/crm/accounts/" + sourceId;
        if (!confirm) {
            redirect.addFlashAttribute("error", "Confirm the merge preview before applying it.");
            return "redirect:" + path;
        }
        return runUpdate(() -> crm.mergeAccounts(actor(session), selectedEntityId(session), sourceId, targetId),
                "/crm/accounts/" + targetId, "Accounts merged. The original account remains as a searchable reference.", redirect);
    }

    /** Appends an account note without allowing later edits to erase its history. */
    @PostMapping("/crm/accounts/notes")
    public String addAccountNote(@RequestParam long accountId, @RequestParam String text,
                                 HttpSession session, RedirectAttributes redirect) {
        return runUpdate(() -> workflows.addAccountNote(actor(session), selectedEntityId(session), accountId, text),
                "/crm/accounts/" + accountId, "Account note added.", redirect);
    }

    /** Assigns or clears an account's territory from its account 360 page. */
    @PostMapping("/crm/accounts/territory")
    public String assignAccountTerritory(@RequestParam long accountId,
                                         @RequestParam(defaultValue = "") String territoryId,
                                         HttpSession session, RedirectAttributes redirect) {
        return runUpdate(() -> workflows.assignTerritory(actor(session), selectedEntityId(session), accountId,
                        optionalId(territoryId)),
                "/crm/accounts/" + accountId, "Account territory assignment updated.", redirect);
    }

    private String runUpdate(Runnable command, String path, String success, RedirectAttributes redirect) {
        try {
            command.run();
            redirect.addFlashAttribute("message", success);
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:" + path;
    }

    private Actor actor(HttpSession session) {
        Object selected = session.getAttribute("persona");
        try {
            return platform.localActor(selected instanceof String id ? id : "viewer");
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The selected local persona is unavailable.", ex);
        }
    }

    private long selectedEntityId(HttpSession session) {
        Object value = session.getAttribute("entityId");
        return value instanceof Number number ? number.longValue() : 1L;
    }

    private static Long optionalId(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Invalid account identifier.", ex);
        }
    }
}
