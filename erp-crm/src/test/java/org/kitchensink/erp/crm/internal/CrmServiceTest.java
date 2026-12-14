// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.internal;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.AddressType;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.crm.api.CrmWorkflowService;
import org.kitchensink.erp.crm.api.ActivityType;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Exercises CRM contracts against the actual Flyway schema, transaction manager and platform audit API. */
@SpringBootTest(classes = CrmTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,classpath:META-INF/kitchensink/crm/db/migration",
        "spring.aop.proxy-target-class=false"
})
class CrmServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);

    @Autowired CrmService crm;
    @Autowired CrmWorkflowService workflows;
    @Autowired PlatformService platform;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactions;

    /** Searches, scopes, validates and pages customer and supplier accounts. */
    @Test
    @Transactional
    void accountSearchHierarchyAndScope() {
        long parent = crm.createAccount(ADMIN, 1, "KS-PARENT", "Kitchen Supply", AccountType.ORGANIZATION,
                null, "CUST-10", null);
        long first = crm.createAccount(ADMIN, 1, "KS-CHILD-1", "Kitchen Supply North",
                AccountType.ORGANIZATION, parent, null, "SUP-10");
        long second = crm.createAccount(ADMIN, 1, "KS-CHILD-2", "Kitchen Supply South",
                AccountType.ORGANIZATION, parent, null, null);
        var firstPage = crm.searchAccounts(VIEWER, 1, "kitchen", 0, 2);
        assertEquals(2, firstPage.entries().size());
        assertTrue(firstPage.hasNext());
        var lastPage = crm.searchAccounts(VIEWER, 1, "kitchen", 1, 2);
        assertEquals(1, lastPage.entries().size());
        assertFalse(lastPage.hasNext());
        assertEquals("SUP-10", crm.account(VIEWER, 1, first).supplierIdentifier());
        assertEquals(parent, crm.account(VIEWER, 1, first).parentAccountId());
        assertEquals(0, crm.searchAccounts(VIEWER, 1, "%", 0, 20).entries().size());
        assertEquals(0, crm.searchAccounts(VIEWER, 1, "_", 0, 20).entries().size());
        assertEquals(first, crm.searchAccounts(VIEWER, 1, "SUP-10", 0, 20).entries().getFirst().id());
        assertEquals(0, crm.searchAccounts(VIEWER, 1, "kitchen", 1000, 20).entries().size());
        assertTrue(crm.searchAccounts(VIEWER, 1, "kitchen", 0, 1).hasNext());

        assertThrows(IllegalArgumentException.class, () -> crm.createAccount(ADMIN, 1, "INVALID REF",
                "Name", AccountType.ORGANIZATION, null, null, null));
        assertThrows(IllegalArgumentException.class, () -> crm.createAccount(ADMIN, 1, "KS-BAD",
                " ", AccountType.ORGANIZATION, null, null, null));
        assertThrows(IllegalArgumentException.class, () -> crm.createAccount(ADMIN, 1, "KS-BAD",
                "Name", null, null, null, null));
        assertThrows(IllegalArgumentException.class, () -> crm.createAccount(ADMIN, 1, "KS-BAD",
                "Name", AccountType.ORGANIZATION, null, "!", null));
        assertThrows(IllegalArgumentException.class, () -> crm.createAccount(ADMIN, 1, "KS-PARENT",
                "Duplicate", AccountType.ORGANIZATION, null, null, null));
        assertThrows(IllegalArgumentException.class, () -> crm.createAccount(ADMIN, 1, "KS-BAD",
                "Bad parent", AccountType.ORGANIZATION, -1L, null, null));
        assertThrows(IllegalArgumentException.class, () -> crm.searchAccounts(VIEWER, 1, null, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> crm.searchAccounts(VIEWER, 1, "x".repeat(101), 0, 10));
        assertThrows(IllegalArgumentException.class, () -> crm.searchAccounts(VIEWER, 1, "", -1, 10));
        assertThrows(IllegalArgumentException.class, () -> crm.searchAccounts(VIEWER, 1, "", 1001, 10));
        assertThrows(IllegalArgumentException.class, () -> crm.searchAccounts(VIEWER, 1, "", 0, 0));
        assertThrows(IllegalArgumentException.class, () -> crm.searchAccounts(VIEWER, 1, "", 0, 101));
        assertThrows(IllegalArgumentException.class, () -> crm.account(VIEWER, 1, -1));
        assertThrows(IllegalArgumentException.class, () -> crm.account(VIEWER, 2, first));
        assertThrows(SecurityException.class, () -> crm.createAccount(VIEWER, 1, "DENIED", "Denied",
                AccountType.PERSON, null, null, null));
        assertThrows(IllegalArgumentException.class, () -> crm.searchAccounts(VIEWER, -1, "", 0, 10));
        assertThrows(IllegalArgumentException.class, () -> crm.searchAccounts(null, 1, "", 0, 10));

        platform.createLegalEntity(ADMIN, "CRM-OTHER", "CRM Other", "EUR");
        long otherEntity = platform.legalEntities(ADMIN).stream().filter(e -> e.code().equals("CRM-OTHER"))
                .findFirst().orElseThrow().id();
        long otherAccount = crm.createAccount(ADMIN, otherEntity, "SAME", "Other Legal Entity",
                AccountType.ORGANIZATION, null, null, null);
        assertEquals(1, crm.searchAccounts(VIEWER, otherEntity, "", 0, 10).entries().size());
        assertThrows(IllegalArgumentException.class, () -> crm.account(VIEWER, otherEntity, parent));
        platform.setViewerEntityAccess(ADMIN, otherEntity, false);
        assertThrows(SecurityException.class, () -> crm.searchAccounts(VIEWER, otherEntity, "", 0, 10));
        assertThrows(SecurityException.class, () -> crm.account(VIEWER, otherEntity, otherAccount));
        assertThrows(SecurityException.class, () -> crm.createAccount(VIEWER, otherEntity, "DENIED", "Denied",
                AccountType.PERSON, null, null, null));
        assertThrows(IllegalArgumentException.class, () -> crm.createAccount(ADMIN, 999, "MISSING", "Missing",
                AccountType.PERSON, null, null, null));

        assertThrows(IllegalArgumentException.class, () -> crm.setAccountParent(ADMIN, 1, parent, parent));
        assertThrows(IllegalArgumentException.class, () -> crm.setAccountParent(ADMIN, 1, parent, first));
        crm.setAccountParent(ADMIN, 1, first, parent);
        crm.setAccountParent(ADMIN, 1, first, parent);
        assertEquals(second, crm.searchAccounts(VIEWER, 1, "South", 0, 10).entries().getFirst().id());
        assertThrows(SecurityException.class, () -> crm.renameAccount(VIEWER, 1, first, "Denied"));
        assertThrows(IllegalArgumentException.class, () -> crm.renameAccount(ADMIN, 1, -1, "Missing"));
        assertThrows(IllegalArgumentException.class, () -> crm.renameAccount(ADMIN, 1, first, " "));
    }

    /** Exercises credit transitions, account/contact consent, contact edits and address snapshots. */
    @Test
    @Transactional
    void contactsConsentCreditAndAddressHistory() {
        long accountId = crm.createAccount(ADMIN, 1, "CRM-CONTACTS", "Northwind Service",
                AccountType.ORGANIZATION, null, null, null);
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.UNASSESSED);
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.ON_HOLD);
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.REJECTED);
        assertEquals(CreditStatus.REJECTED, crm.account(VIEWER, 1, accountId).creditStatus());
        assertThrows(IllegalArgumentException.class, () -> crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED));
        assertThrows(IllegalArgumentException.class, () -> crm.setCreditStatus(ADMIN, 1, accountId, null));
        assertThrows(SecurityException.class, () -> crm.setCreditStatus(VIEWER, 1, accountId, CreditStatus.APPROVED));
        crm.setAccountMarketingConsent(ADMIN, 1, accountId, true);
        crm.setAccountMarketingConsent(ADMIN, 1, accountId, true);
        assertTrue(crm.account(VIEWER, 1, accountId).marketingConsent());
        assertThrows(IllegalArgumentException.class, () -> crm.setAccountMarketingConsent(ADMIN, 1, 999, true));

        long contactId = crm.createContact(ADMIN, 1, accountId, "Avery Example", "Buyer",
                "avery@example.invalid", "000-000-0000", false);
        assertEquals("avery@example.invalid", crm.contacts(VIEWER, 1, accountId).getFirst().email());
        crm.updateContact(ADMIN, 1, accountId, contactId, "Avery Example", "Buyer",
                "avery@example.invalid", "000-000-0000");
        crm.updateContact(ADMIN, 1, accountId, contactId, "Avery Example", "Procurement",
                "avery@example.invalid", "000-000-1111");
        crm.setContactMarketingConsent(ADMIN, 1, accountId, contactId, true);
        crm.setContactMarketingConsent(ADMIN, 1, accountId, contactId, true);
        assertTrue(crm.contacts(VIEWER, 1, accountId).getFirst().marketingConsent());
        assertThrows(IllegalArgumentException.class, () -> crm.createContact(ADMIN, 1, accountId, " ", "", "", "", false));
        assertThrows(IllegalArgumentException.class, () -> crm.createContact(ADMIN, 1, accountId, "Bad", "", "invalid email", "", false));
        assertThrows(IllegalArgumentException.class, () -> crm.updateContact(ADMIN, 1, accountId, -1, "Bad", "", "", ""));
        assertThrows(IllegalArgumentException.class, () -> crm.setContactMarketingConsent(ADMIN, 1, accountId, -1, true));
        assertThrows(IllegalArgumentException.class, () -> crm.contacts(VIEWER, 1, -1));
        assertThrows(SecurityException.class, () -> crm.createContact(VIEWER, 1, accountId, "Denied", "", "", "", false));

        long addressId = crm.createAddress(ADMIN, 1, accountId, AddressType.BILLING, "1 Example Street", "",
                "North City", "", "N1 1AA", "GB");
        assertEquals(1, crm.addresses(VIEWER, 1, accountId).getFirst().revision());
        assertTrue(crm.addressHistory(VIEWER, 1, accountId, addressId).isEmpty());
        crm.updateAddress(ADMIN, 1, accountId, addressId, AddressType.BILLING, "1 Example Street", "",
                "North City", "", "N1 1AA", "GB");
        assertTrue(crm.addressHistory(VIEWER, 1, accountId, addressId).isEmpty());
        crm.updateAddress(ADMIN, 1, accountId, addressId, AddressType.SHIPPING, "2 Example Street", "Unit 4",
                "South City", "Southshire", "S2 2BB", "GB");
        var current = crm.addresses(VIEWER, 1, accountId).getFirst();
        assertEquals(2, current.revision());
        assertEquals("2 Example Street", current.line1());
        var history = crm.addressHistory(VIEWER, 1, accountId, addressId);
        assertEquals(1, history.size());
        assertEquals(1, history.getFirst().revision());
        assertEquals("1 Example Street", history.getFirst().line1());
        assertEquals("admin", history.getFirst().changedBy());
        assertTrue(history.getFirst().changedAt() != null);
        assertThrows(IllegalArgumentException.class, () -> crm.createAddress(ADMIN, 1, accountId, null,
                "1 Main", "", "City", "", "1000", "GB"));
        assertThrows(IllegalArgumentException.class, () -> crm.createAddress(ADMIN, 1, accountId, AddressType.BILLING,
                " ", "", "City", "", "1000", "GB"));
        assertThrows(IllegalArgumentException.class, () -> crm.createAddress(ADMIN, 1, accountId, AddressType.BILLING,
                "1 Main", "", "City", "", "1000", "gb"));
        assertThrows(IllegalArgumentException.class, () -> crm.updateAddress(ADMIN, 1, accountId, -1, AddressType.BILLING,
                "1 Main", "", "City", "", "1000", "GB"));
        assertThrows(IllegalArgumentException.class, () -> crm.addresses(VIEWER, 1, -1));
        assertThrows(IllegalArgumentException.class, () -> crm.addressHistory(VIEWER, 1, accountId, -1));
        assertThrows(SecurityException.class, () -> crm.updateAddress(VIEWER, 1, accountId, addressId,
                AddressType.BILLING, "Denied", "", "City", "", "1000", "GB"));
        assertThrows(IllegalArgumentException.class, () -> crm.addressHistory(VIEWER, 1, accountId, 999));
        assertThrows(IllegalArgumentException.class, () -> crm.updateAddress(ADMIN, 1, accountId, addressId,
                AddressType.BILLING, "x".repeat(121), "", "City", "", "1000", "GB"));
        assertThrows(IllegalArgumentException.class, () -> crm.createAddress(ADMIN, 1, accountId, AddressType.BILLING,
                "1 Main", "", "City", "", "1000", "G1"));
    }

    /** Checks that each material address field independently causes a retained revision. */
    @Test
    @Transactional
    void addressFieldChangesCreateHistory() {
        long accountId = crm.createAccount(ADMIN, 1, "CRM-ADDRESS-FIELDS", "Address Field Account",
                AccountType.ORGANIZATION, null, null, null);
        String[] line1 = {"1 Example Street", "2 Example Street"};
        String[] line2 = {"", "Unit 2"};
        String[] city = {"North City", "South City"};
        String[] region = {"", "Northshire"};
        String[] postalCode = {"N1 1AA", "S2 2BB"};
        String[] countryCode = {"GB", "US"};
        AddressType[] types = {AddressType.BILLING, AddressType.SHIPPING};

        for (int field = 0; field < 7; field++) {
            long addressId = crm.createAddress(ADMIN, 1, accountId, types[0], line1[0], line2[0],
                    city[0], region[0], postalCode[0], countryCode[0]);
            crm.updateAddress(ADMIN, 1, accountId, addressId,
                    field == 0 ? types[1] : types[0],
                    field == 1 ? line1[1] : line1[0],
                    field == 2 ? line2[1] : line2[0],
                    field == 3 ? city[1] : city[0],
                    field == 4 ? region[1] : region[0],
                    field == 5 ? postalCode[1] : postalCode[0],
                    field == 6 ? countryCode[1] : countryCode[0]);
            assertEquals(1, crm.addressHistory(VIEWER, 1, accountId, addressId).size());
        }
    }

    /** Keeps account, hierarchy, addresses, contacts and shared audit consistent during merge. */
    @Test
    @Transactional
    void duplicateReviewAndMergePreserveReferences() {
        long source = crm.createAccount(ADMIN, 1, "CRM-SOURCE", "Example Kitchens",
                AccountType.ORGANIZATION, null, "CUST-MERGE", null);
        long intermediate = crm.createAccount(ADMIN, 1, "CRM-INTERMEDIATE", "Example Branch",
                AccountType.ORGANIZATION, source, null, null);
        long target = crm.createAccount(ADMIN, 1, "CRM-TARGET", "Example Kitchens",
                AccountType.ORGANIZATION, intermediate, null, "SUP-MERGE");
        long contact = crm.createContact(ADMIN, 1, source, "Casey Example", "Buyer",
                "casey@example.invalid", "", true);
        long address = crm.createAddress(ADMIN, 1, source, AddressType.SHIPPING, "3 Merge Road", "",
                "Example City", "", "E3 3EE", "GB");
        long territory = workflows.createTerritory(ADMIN, 1, "T-MERGE", "Merge Territory");
        workflows.assignTerritory(ADMIN, 1, source, territory);
        long opportunity = workflows.createOpportunity(ADMIN, 1, source, "OPP-MERGE", "Merged pipeline",
                java.math.BigDecimal.valueOf(250), java.time.LocalDate.of(2027, 9, 30));
        long activity = workflows.recordActivity(ADMIN, 1, source, null, null, ActivityType.NOTE,
                "Merge context", "", null, null);
        workflows.addAccountNote(ADMIN, 1, source, "Merge note");
        crm.setAccountMarketingConsent(ADMIN, 1, source, true);
        long campaign = workflows.createCampaign(ADMIN, 1, "CMP-MERGE", "Merge snapshot",
                AccountType.ORGANIZATION);
        workflows.activateCampaign(ADMIN, 1, campaign);
        assertTrue(crm.potentialDuplicates(VIEWER, 1, source).stream().anyMatch(a -> a.id() == target));
        int auditBefore = platform.audit(ADMIN).size();

        crm.mergeAccounts(ADMIN, 1, source, target);
        crm.mergeAccounts(ADMIN, 1, source, target);

        assertEquals(target, crm.account(VIEWER, 1, source).mergedIntoAccountId());
        assertEquals("CUST-MERGE", crm.account(VIEWER, 1, source).customerIdentifier());
        assertEquals(target, crm.account(VIEWER, 1, intermediate).parentAccountId());
        assertNull(crm.account(VIEWER, 1, target).parentAccountId());
        assertEquals(contact, crm.contacts(VIEWER, 1, target).getFirst().id());
        assertEquals(1, crm.addresses(VIEWER, 1, target).size());
        assertEquals(address, crm.addresses(VIEWER, 1, target).getFirst().id());
        assertEquals("SUP-MERGE", crm.account(VIEWER, 1, target).supplierIdentifier());
        assertFalse(crm.account(VIEWER, 1, target).marketingConsent());
        assertEquals(territory, workflows.accountTerritory(VIEWER, 1, target).id());
        assertEquals(territory, jdbc.queryForObject(
                "SELECT territory_id FROM crm_opportunity WHERE id = ?", Long.class, opportunity));
        assertEquals(target, workflows.opportunity(VIEWER, 1, opportunity).accountId());
        var mergedActivity = workflows.searchActivities(VIEWER, 1, "Merge context", null, null, 0, 10)
                .entries().getFirst();
        assertEquals(activity, mergedActivity.id());
        assertEquals(target, mergedActivity.accountId());
        assertEquals("Merge note", workflows.accountNotes(VIEWER, 1, target, "", 0, 10)
                .entries().getFirst().text());
        var mergedCampaignMember = workflows.campaignMembers(VIEWER, 1, campaign, "", 0, 10)
                .entries().getFirst();
        assertEquals(target, mergedCampaignMember.accountId());
        assertEquals("CRM-SOURCE", mergedCampaignMember.accountReference());
        assertTrue(crm.potentialDuplicates(VIEWER, 1, target).isEmpty());
        assertEquals(auditBefore + 1, platform.audit(ADMIN).size());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM crm_account_merge_history "
                + "WHERE source_account_id = ? AND target_account_id = ?", Integer.class, source, target));
        assertThrows(IllegalArgumentException.class, () -> crm.renameAccount(ADMIN, 1, source, "No longer editable"));
        long another = crm.createAccount(ADMIN, 1, "CRM-ANOTHER", "Another",
                AccountType.ORGANIZATION, null, null, null);
        assertThrows(IllegalArgumentException.class, () -> crm.mergeAccounts(ADMIN, 1, source, another));
        assertThrows(IllegalArgumentException.class, () -> crm.mergeAccounts(ADMIN, 1, target, source));
        assertThrows(IllegalArgumentException.class, () -> crm.mergeAccounts(ADMIN, 1, target, target));
        assertThrows(IllegalArgumentException.class, () -> crm.mergeAccounts(ADMIN, 1, target, 9999));
        assertThrows(SecurityException.class, () -> crm.mergeAccounts(VIEWER, 1, target, another));
    }

    /** Concurrent identical merge requests commit one transfer and one audit event. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentDuplicateMergeRetriesAreIdempotent() throws Exception {
        long source = crm.createAccount(ADMIN, 1, "CRM-RACE-SOURCE", "CRM Race Replay",
                AccountType.ORGANIZATION, null, null, null);
        long target = crm.createAccount(ADMIN, 1, "CRM-RACE-TARGET", "CRM Race Replay",
                AccountType.ORGANIZATION, null, null, null);
        long contact = crm.createContact(ADMIN, 1, source, "Concurrent Contact", "Buyer",
                "concurrent@example.invalid", "", false);
        int auditBefore = platform.audit(ADMIN).size();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> {
                ready.countDown();
                start.await();
                crm.mergeAccounts(ADMIN, 1, source, target);
                return null;
            });
            var second = executor.submit(() -> {
                ready.countDown();
                start.await();
                crm.mergeAccounts(ADMIN, 1, source, target);
                return null;
            });
            try {
                assertTrue(ready.await(10, TimeUnit.SECONDS));
            } finally {
                start.countDown();
            }
            first.get(10, TimeUnit.SECONDS);
            second.get(10, TimeUnit.SECONDS);
        }

        assertEquals(target, crm.account(VIEWER, 1, source).mergedIntoAccountId());
        assertEquals(contact, crm.contacts(VIEWER, 1, target).getFirst().id());
        assertTrue(crm.contacts(VIEWER, 1, source).isEmpty());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM crm_account_merge_history "
                + "WHERE entity_id = ? AND source_account_id = ? AND target_account_id = ?",
                Integer.class, 1, source, target));
        assertEquals(auditBefore + 1, platform.audit(ADMIN).size());
    }

    /** Competing reviewed targets leave one complete merge and reject the stale request. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentCompetingMergeTargetsHaveSingleWinner() throws Exception {
        long source = crm.createAccount(ADMIN, 1, "CRM-RACE-COMPETING-SOURCE", "CRM Race Conflict",
                AccountType.ORGANIZATION, null, null, null);
        long firstTarget = crm.createAccount(ADMIN, 1, "CRM-RACE-COMPETING-ONE", "CRM Race Conflict",
                AccountType.ORGANIZATION, null, null, null);
        long secondTarget = crm.createAccount(ADMIN, 1, "CRM-RACE-COMPETING-TWO", "CRM Race Conflict",
                AccountType.ORGANIZATION, null, null, null);
        long contact = crm.createContact(ADMIN, 1, source, "Competing Contact", "Buyer",
                "competing@example.invalid", "", false);
        assertEquals(2, crm.potentialDuplicates(VIEWER, 1, source).size());
        int auditBefore = platform.audit(ADMIN).size();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> {
                ready.countDown();
                start.await();
                try {
                    crm.mergeAccounts(ADMIN, 1, source, firstTarget);
                    return true;
                } catch (IllegalArgumentException expected) {
                    return false;
                }
            });
            var second = executor.submit(() -> {
                ready.countDown();
                start.await();
                try {
                    crm.mergeAccounts(ADMIN, 1, source, secondTarget);
                    return true;
                } catch (IllegalArgumentException expected) {
                    return false;
                }
            });
            try {
                assertTrue(ready.await(10, TimeUnit.SECONDS));
            } finally {
                start.countDown();
            }
            boolean firstMerged = first.get(10, TimeUnit.SECONDS);
            boolean secondMerged = second.get(10, TimeUnit.SECONDS);
            assertTrue(firstMerged ^ secondMerged);
        }

        long mergedInto = crm.account(VIEWER, 1, source).mergedIntoAccountId();
        assertTrue(mergedInto == firstTarget || mergedInto == secondTarget);
        assertEquals(mergedInto, jdbc.queryForObject("SELECT target_account_id FROM crm_account_merge_history "
                + "WHERE entity_id = ? AND source_account_id = ?", Long.class, 1, source));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM crm_account_merge_history "
                + "WHERE entity_id = ? AND source_account_id = ?", Integer.class, 1, source));
        assertEquals(contact, crm.contacts(VIEWER, 1, mergedInto).getFirst().id());
        long losingTarget = mergedInto == firstTarget ? secondTarget : firstTarget;
        assertTrue(crm.contacts(VIEWER, 1, losingTarget).isEmpty());
        assertTrue(crm.contacts(VIEWER, 1, source).isEmpty());
        assertEquals(auditBefore + 1, platform.audit(ADMIN).size());
    }

    /** CRM-009: merging applies restrictive consent and preserves the target's independent credit decision. */
    @Test
    @Transactional
    void mergeUsesRestrictiveConsentAndPreservesTargetCredit() {
        long source = crm.createAccount(ADMIN, 1, "CRM-MERGE-CONSENT-SOURCE", "Source Account",
                AccountType.ORGANIZATION, null, null, null);
        long target = crm.createAccount(ADMIN, 1, "CRM-MERGE-CONSENT-TARGET", "Target Account",
                AccountType.ORGANIZATION, null, null, null);
        crm.setAccountMarketingConsent(ADMIN, 1, target, true);
        crm.setCreditStatus(ADMIN, 1, source, CreditStatus.REJECTED);
        crm.setCreditStatus(ADMIN, 1, target, CreditStatus.ON_HOLD);

        crm.mergeAccounts(ADMIN, 1, source, target);

        assertFalse(crm.account(VIEWER, 1, target).marketingConsent());
        assertEquals(CreditStatus.ON_HOLD, crm.account(VIEWER, 1, target).creditStatus());
        assertEquals(CreditStatus.REJECTED, crm.account(VIEWER, 1, source).creditStatus());
    }

    /** Confirms CRM writes and their platform audit events share the caller transaction. */
    @Test
    void accountAndAuditRollbackTogether() {
        int auditBefore = platform.audit(ADMIN).size();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            crm.createAccount(ADMIN, 1, "CRM-ROLLBACK", "Rollback Account",
                    AccountType.ORGANIZATION, null, null, null);
            assertEquals(1, crm.searchAccounts(ADMIN, 1, "CRM-ROLLBACK", 0, 10).entries().size());
            status.setRollbackOnly();
        });
        assertTrue(crm.searchAccounts(ADMIN, 1, "CRM-ROLLBACK", 0, 10).entries().isEmpty());
        assertEquals(auditBefore, platform.audit(ADMIN).size());
    }
}
