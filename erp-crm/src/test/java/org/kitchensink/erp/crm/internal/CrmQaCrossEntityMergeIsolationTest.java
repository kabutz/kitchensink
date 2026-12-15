// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.AddressType;
import org.kitchensink.erp.crm.api.ActivityType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.crm.api.CrmWorkflowService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Independently checks that rejected cross-entity merges preserve CRM references and audit history. */
@SpringBootTest(classes = CrmTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_qa_merge_entity_isolation;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration",
        "spring.aop.proxy-target-class=false"
})
class CrmQaCrossEntityMergeIsolationTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate DATE = LocalDate.of(2031, 4, 5);

    @Autowired CrmService crm;
    @Autowired CrmWorkflowService workflows;
    @Autowired PlatformService platform;
    @Autowired JdbcTemplate jdbc;

    /** A foreign target cannot absorb any source relationships or emit merge effects. */
    @Test
    void crossEntityMergeRejectsWithoutMovingReferencesOrWritingHistory() {
        long sourceEntityId = createEntity("QA-CRM-SOURCE");
        long targetEntityId = createEntity("QA-CRM-TARGET");
        long source = crm.createAccount(ADMIN, sourceEntityId, "QA-SOURCE", "QA Source",
                AccountType.ORGANIZATION, null, null, null);
        long child = crm.createAccount(ADMIN, sourceEntityId, "QA-CHILD", "QA Child",
                AccountType.ORGANIZATION, source, null, null);
        long target = crm.createAccount(ADMIN, targetEntityId, "QA-TARGET", "QA Target",
                AccountType.ORGANIZATION, null, null, null);
        long contact = crm.createContact(ADMIN, sourceEntityId, source, "QA Contact", "Buyer",
                "qa@example.invalid", "", false);
        long address = crm.createAddress(ADMIN, sourceEntityId, source, AddressType.SHIPPING,
                "1 QA Road", "", "QA City", "", "Q1 1AA", "GB");
        long opportunity = workflows.createOpportunity(ADMIN, sourceEntityId, source, "QA-OPPORTUNITY",
                "QA opportunity", new BigDecimal("25.00"), DATE.plusDays(30));
        long activity = workflows.recordActivity(ADMIN, sourceEntityId, source, null, null,
                ActivityType.NOTE, "QA merge activity", "Source-only activity", null, null);
        workflows.addAccountNote(ADMIN, sourceEntityId, source, "Source-only note");
        int auditCountBefore = platform.audit(ADMIN).size();
        int mergeHistoryBefore = jdbc.queryForObject("SELECT COUNT(*) FROM crm_account_merge_history",
                Integer.class);

        assertThrows(IllegalArgumentException.class,
                () -> crm.mergeAccounts(ADMIN, sourceEntityId, source, target));

        assertNull(crm.account(ADMIN, sourceEntityId, source).mergedIntoAccountId());
        assertNull(crm.account(ADMIN, targetEntityId, target).mergedIntoAccountId());
        assertEquals(source, crm.account(ADMIN, sourceEntityId, child).parentAccountId());
        assertEquals(contact, crm.contacts(ADMIN, sourceEntityId, source).getFirst().id());
        assertEquals(address, crm.addresses(ADMIN, sourceEntityId, source).getFirst().id());
        assertEquals(source, workflows.opportunity(ADMIN, sourceEntityId, opportunity).accountId());
        assertEquals(source, workflows.searchActivities(ADMIN, sourceEntityId,
                "QA merge activity", null, null, 0, 10).entries().getFirst().accountId());
        assertEquals("Source-only note", workflows.accountNotes(ADMIN, sourceEntityId, source,
                "", 0, 10).entries().getFirst().text());
        assertEquals(mergeHistoryBefore, jdbc.queryForObject("SELECT COUNT(*) FROM crm_account_merge_history",
                Integer.class));
        assertEquals(auditCountBefore, platform.audit(ADMIN).size());
        assertEquals(0, crm.contacts(ADMIN, targetEntityId, target).size());
        assertEquals(0, crm.addresses(ADMIN, targetEntityId, target).size());
    }

    private long createEntity(String code) {
        platform.createLegalEntity(ADMIN, code, code + " entity", "EUR");
        return platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow().id();
    }
}