// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.ActivityStatus;
import org.kitchensink.erp.crm.api.ActivityType;
import org.kitchensink.erp.crm.api.CampaignStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.crm.api.CrmWorkflowService;
import org.kitchensink.erp.crm.api.LeadStatus;
import org.kitchensink.erp.crm.api.OpportunityStage;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Covers lead, conversion, pipeline, follow-up, territory, campaign and note persistence. */
@SpringBootTest(classes = CrmTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_workflow_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,classpath:META-INF/kitchensink/crm/db/migration",
        "spring.aop.proxy-target-class=false"
})
class CrmWorkflowServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);

    @Autowired CrmWorkflowService workflows;
    @Autowired CrmService crm;
    @Autowired PlatformService platform;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactions;

    /** Qualifies and converts once, retaining lead history and coupled account/contact state. */
    @Test
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void leadQualificationConversionAndRollback() {
        long leadId = workflows.createLead(ADMIN, 1, "LEAD-001", "Riley Example", "Riley Kitchens",
                AccountType.ORGANIZATION, "riley@example.invalid", "000-000-2000", "Trade show");
        assertEquals(LeadStatus.NEW, workflows.lead(VIEWER, 1, leadId).status());
        assertEquals("NEW", workflows.leadHistory(VIEWER, 1, leadId).getFirst().toStatus());
        assertEquals(1, workflows.searchLeads(VIEWER, 1, "RILEY", null, 0, 1).entries().size());
        assertEquals(1, workflows.searchLeads(VIEWER, 1, "riley@example", null, 0, 1).entries().size());
        assertEquals(0, workflows.searchLeads(VIEWER, 1, "missing", LeadStatus.NEW, 0, 10).entries().size());
        assertThrows(IllegalArgumentException.class, () -> workflows.convertLead(ADMIN, 1, leadId));
        workflows.qualifyLead(ADMIN, 1, leadId, true);
        int historySize = workflows.leadHistory(VIEWER, 1, leadId).size();
        int auditSize = platform.audit(ADMIN).size();
        workflows.qualifyLead(ADMIN, 1, leadId, true);
        assertEquals(historySize, workflows.leadHistory(VIEWER, 1, leadId).size());
        assertEquals(auditSize, platform.audit(ADMIN).size());

        int auditBeforeConversion = platform.audit(ADMIN).size();
        long accountId = workflows.convertLead(ADMIN, 1, leadId);
        int auditAfterConversion = platform.audit(ADMIN).size();
        assertEquals(accountId, workflows.convertLead(ADMIN, 1, leadId));
        assertEquals(auditAfterConversion, platform.audit(ADMIN).size());
        assertEquals("LEAD-LEAD-001", crm.account(VIEWER, 1, accountId).reference());
        assertEquals("LEAD-" + leadId, crm.account(VIEWER, 1, accountId).customerIdentifier(),
                "converted leads must be eligible as quotation customers");
        assertTrue(auditAfterConversion > auditBeforeConversion);
        assertEquals("riley@example.invalid", crm.contacts(VIEWER, 1, accountId).getFirst().email());
        assertEquals(LeadStatus.CONVERTED, workflows.lead(VIEWER, 1, leadId).status());
        assertEquals("CONVERTED", workflows.leadHistory(VIEWER, 1, leadId).getLast().toStatus());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM crm_account WHERE reference = 'LEAD-LEAD-001'",
                Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM crm_contact WHERE account_id = ?",
                Integer.class, accountId));
        assertThrows(IllegalArgumentException.class, () -> workflows.qualifyLead(ADMIN, 1, leadId, false));
    }

    /** Generates collision-safe lead IDs within an entity without treating another entity's ID as a conflict. */
    @Test
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void leadCustomerIdentifierIsEntityUniqueAndCollisionSafe() {
        long unconflictedLead = workflows.createLead(ADMIN, 1, "LEAD-ENTITY-SCOPE", "Entity-scoped Lead", "",
                AccountType.PERSON, "", "", "");
        workflows.qualifyLead(ADMIN, 1, unconflictedLead, true);
        String baseIdentifier = "LEAD-" + unconflictedLead;
        platform.createLegalEntity(ADMIN, "CRM-LEAD-OTHER", "Lead Identifier Other", "EUR");
        long otherEntity = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals("CRM-LEAD-OTHER"))
                .findFirst()
                .orElseThrow()
                .id();
        crm.createAccount(ADMIN, otherEntity, "OTHER-LEAD-ID", "Other Lead Identifier",
                AccountType.ORGANIZATION, null, baseIdentifier, null);

        long unconflictedAccount = workflows.convertLead(ADMIN, 1, unconflictedLead);
        assertEquals(baseIdentifier, crm.account(VIEWER, 1, unconflictedAccount).customerIdentifier());

        long conflictingLead = workflows.createLead(ADMIN, 1, "LEAD-COLLISION-SUFFIX", "Colliding Lead", "",
                AccountType.PERSON, "", "", "");
        workflows.qualifyLead(ADMIN, 1, conflictingLead, true);
        String conflictingIdentifier = "LEAD-" + conflictingLead;
        crm.createAccount(ADMIN, 1, "PREEXISTING-" + conflictingLead, "Existing Identifier",
                AccountType.ORGANIZATION, null, conflictingIdentifier, null);

        long convertedAccount = workflows.convertLead(ADMIN, 1, conflictingLead);
        assertEquals(conflictingIdentifier + "-2",
                crm.account(VIEWER, 1, convertedAccount).customerIdentifier());
        assertEquals(convertedAccount, workflows.convertLead(ADMIN, 1, conflictingLead));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM crm_account WHERE entity_id = 1 "
                + "AND customer_identifier = ?", Integer.class, conflictingIdentifier));
    }

    /** Rolls back conversion's account/contact writes and shared audit when a caller aborts. */
    @Test
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void leadConversionRollsBackAtomically() {
        long rollbackLead = workflows.createLead(ADMIN, 1, "LEAD-ROLLBACK", "Taylor Example", "Taylor Tools",
                AccountType.ORGANIZATION, "", "", "");
        workflows.qualifyLead(ADMIN, 1, rollbackLead, true);
        int auditBeforeRollback = platform.audit(ADMIN).size();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            workflows.convertLead(ADMIN, 1, rollbackLead);
            status.setRollbackOnly();
        });
        assertEquals(LeadStatus.QUALIFIED, workflows.lead(VIEWER, 1, rollbackLead).status());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM crm_account WHERE reference = 'LEAD-LEAD-ROLLBACK'",
                Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM crm_account WHERE entity_id = 1 "
                + "AND customer_identifier = ?", Integer.class, "LEAD-" + rollbackLead));
        assertEquals(auditBeforeRollback, platform.audit(ADMIN).size());
    }

    /** Serializes concurrent retries so they share exactly one converted account and history event. */
    @Test
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void concurrentLeadConversionIsIdempotent() throws Exception {
        long leadId = workflows.createLead(ADMIN, 1, "LEAD-CONCURRENT", "Casey Example", "Casey Works",
                AccountType.ORGANIZATION, "", "", "");
        workflows.qualifyLead(ADMIN, 1, leadId, true);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> {
                start.await();
                return workflows.convertLead(ADMIN, 1, leadId);
            });
            var second = executor.submit(() -> {
                start.await();
                return workflows.convertLead(ADMIN, 1, leadId);
            });
            start.countDown();
            long firstAccount = first.get(10, TimeUnit.SECONDS);
            long secondAccount = second.get(10, TimeUnit.SECONDS);
            assertEquals(firstAccount, secondAccount);
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM crm_account "
                    + "WHERE reference = 'LEAD-LEAD-CONCURRENT'", Integer.class));
            assertEquals(1, workflows.leadHistory(VIEWER, 1, leadId).stream()
                    .filter(event -> event.toStatus().equals(LeadStatus.CONVERTED.name())).count());
        }
    }

    /** Rejects bad lead data, duplicate references, disqualification conversion and unauthorized access. */
    @Test
    @Transactional
    void leadValidationAndScope() {
        assertThrows(IllegalArgumentException.class, () -> workflows.searchLeads(null, 1, "", null, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> workflows.searchLeads(VIEWER, 0, "", null, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> workflows.createLead(ADMIN, 1, "bad reference",
                "Name", "Company", AccountType.ORGANIZATION, "", "", ""));
        assertThrows(IllegalArgumentException.class, () -> workflows.createLead(ADMIN, 1, "LEAD-BAD",
                " ", "Company", AccountType.ORGANIZATION, "", "", ""));
        assertThrows(IllegalArgumentException.class, () -> workflows.createLead(ADMIN, 1, "LEAD-BAD",
                "Name", "", AccountType.ORGANIZATION, "", "", ""));
        assertThrows(IllegalArgumentException.class, () -> workflows.createLead(ADMIN, 1, "LEAD-BAD",
                "Name", "", AccountType.PERSON, "bad email", "", ""));
        assertThrows(IllegalArgumentException.class, () -> workflows.createLead(ADMIN, 1, "LEAD-BAD",
                "Name", "", null, "", "", ""));
        long leadId = workflows.createLead(ADMIN, 1, "LEAD-DUP", "Name", "", AccountType.PERSON, "", "", "");
        assertThrows(IllegalArgumentException.class, () -> workflows.createLead(ADMIN, 1, "LEAD-DUP",
                "Other", "", AccountType.PERSON, "", "", ""));
        workflows.qualifyLead(ADMIN, 1, leadId, false);
        assertThrows(IllegalArgumentException.class, () -> workflows.qualifyLead(ADMIN, 1, leadId, true));
        assertThrows(IllegalArgumentException.class, () -> workflows.convertLead(ADMIN, 1, leadId));
        assertThrows(SecurityException.class, () -> workflows.createLead(VIEWER, 1, "LEAD-DENIED",
                "Name", "", AccountType.PERSON, "", "", ""));
        platform.createLegalEntity(ADMIN, "CRM-WORKFLOW-OTHER", "Workflow Other", "EUR");
        long otherId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals("CRM-WORKFLOW-OTHER")).findFirst().orElseThrow().id();
        platform.setViewerEntityAccess(ADMIN, otherId, false);
        assertThrows(SecurityException.class, () -> workflows.searchLeads(VIEWER, otherId, "", null, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> workflows.searchLeads(VIEWER, 999, "", null, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> workflows.searchLeads(VIEWER, 1, "x".repeat(101),
                null, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> workflows.searchLeads(VIEWER, 1, "", null, -1, 10));
        assertThrows(IllegalArgumentException.class, () -> workflows.searchLeads(VIEWER, 1, "", null, 0, 101));
        assertThrows(IllegalArgumentException.class, () -> workflows.searchLeads(VIEWER, 1, "", null, 1001, 10));
        assertThrows(IllegalArgumentException.class, () -> workflows.lead(VIEWER, 1, -1));
        assertThrows(IllegalArgumentException.class, () -> workflows.leadHistory(VIEWER, 1, 99999));
    }

    /** Enforces pipeline stages and estimate revision snapshots using exact decimal values. */
    @Test
    @Transactional
    void opportunityStagesAndAmendments() {
        long territoryId = workflows.createTerritory(ADMIN, 1, "T-NORTH", "Northern Region");
        long accountId = crm.createAccount(ADMIN, 1, "CRM-PIPELINE", "Pipeline Account",
                AccountType.ORGANIZATION, null, null, null);
        workflows.assignTerritory(ADMIN, 1, accountId, territoryId);
        workflows.assignTerritory(ADMIN, 1, accountId, territoryId);
        assertEquals(territoryId, workflows.accountTerritory(VIEWER, 1, accountId).id());
        assertEquals(1, workflows.territoryAssignmentHistory(VIEWER, 1, accountId).size());

        long opportunityId = workflows.createOpportunity(ADMIN, 1, accountId, "OPP-001",
                "Kitchen installation", new BigDecimal("1250.00"), LocalDate.of(2027, 3, 31));
        var opportunity = workflows.opportunity(VIEWER, 1, opportunityId);
        assertEquals(new BigDecimal("1250.00"), opportunity.estimatedValue());
        assertEquals("EUR", opportunity.currency());
        assertEquals(territoryId, jdbc.queryForObject("SELECT territory_id FROM crm_opportunity WHERE id = ?",
                Long.class, opportunityId));
        assertEquals(1, workflows.opportunityHistory(VIEWER, 1, opportunityId).size());

        int auditCountBeforeAmendment = platform.audit(ADMIN).size();
        workflows.amendOpportunity(ADMIN, 1, opportunityId, new BigDecimal("1300.50"),
                LocalDate.of(2027, 4, 30));
        int auditCountAfterAmendment = platform.audit(ADMIN).size();
        workflows.amendOpportunity(ADMIN, 1, opportunityId, new BigDecimal("1300.50"),
                LocalDate.of(2027, 4, 30));
        var revisions = workflows.opportunityRevisions(VIEWER, 1, opportunityId);
        assertEquals(1, revisions.size());
        assertEquals(1, revisions.getFirst().revision());
        assertEquals(new BigDecimal("1250.00"), revisions.getFirst().estimatedValue());
        assertEquals(LocalDate.of(2027, 3, 31), revisions.getFirst().expectedCloseDate());
        var amendedOpportunity = workflows.opportunity(VIEWER, 1, opportunityId);
        assertEquals(new BigDecimal("1300.50"), amendedOpportunity.estimatedValue());
        assertEquals(LocalDate.of(2027, 4, 30), amendedOpportunity.expectedCloseDate());
        assertEquals(auditCountBeforeAmendment + 1, auditCountAfterAmendment);
        assertEquals(auditCountAfterAmendment, platform.audit(ADMIN).size());
        int auditCountBeforeRejectedChanges = platform.audit(ADMIN).size();
        assertThrows(IllegalArgumentException.class, () -> workflows.amendOpportunity(ADMIN, 1, opportunityId,
                new BigDecimal("-0.01"), LocalDate.of(2027, 4, 30)));
        assertThrows(IllegalArgumentException.class, () -> workflows.amendOpportunity(ADMIN, 1, opportunityId,
                new BigDecimal("1.005"), LocalDate.of(2027, 4, 30)));
        assertThrows(SecurityException.class, () -> workflows.amendOpportunity(VIEWER, 1, opportunityId,
                BigDecimal.ONE, LocalDate.of(2027, 4, 30)));
        assertThrows(IllegalArgumentException.class, () -> workflows.createOpportunity(ADMIN, 1, accountId,
                "OPP-BAD", "Bad amount", null, LocalDate.of(2027, 4, 30)));
        assertThrows(IllegalArgumentException.class, () -> workflows.createOpportunity(ADMIN, 1, accountId,
                "OPP-BAD", "Bad date", BigDecimal.ONE, null));
        assertThrows(IllegalArgumentException.class, () -> workflows.createOpportunity(ADMIN, 1, accountId,
                "OPP-BAD", "Negative", new BigDecimal("-1"), LocalDate.of(2027, 4, 30)));
        assertThrows(IllegalArgumentException.class, () -> workflows.createOpportunity(ADMIN, 1, accountId,
                "OPP-001", "Duplicate reference", BigDecimal.ONE, LocalDate.of(2027, 4, 30)));
        assertThrows(IllegalArgumentException.class, () -> workflows.createOpportunity(ADMIN, 1, accountId,
                "OPP-LARGE", "Excess precision", new BigDecimal("999999999999999999.99"),
                LocalDate.of(2027, 4, 30)));
        assertEquals(amendedOpportunity, workflows.opportunity(VIEWER, 1, opportunityId));
        assertEquals(1, workflows.opportunityRevisions(VIEWER, 1, opportunityId).size());
        assertEquals(auditCountBeforeRejectedChanges, platform.audit(ADMIN).size());

        workflows.changeOpportunityStage(ADMIN, 1, opportunityId, OpportunityStage.QUALIFICATION);
        assertThrows(IllegalArgumentException.class,
                () -> workflows.changeOpportunityStage(ADMIN, 1, opportunityId, OpportunityStage.PROSPECTING));
        workflows.changeOpportunityStage(ADMIN, 1, opportunityId, OpportunityStage.PROPOSAL);
        workflows.changeOpportunityStage(ADMIN, 1, opportunityId, OpportunityStage.WON);
        assertThrows(IllegalArgumentException.class, () -> workflows.changeOpportunityStage(
                ADMIN, 1, opportunityId, OpportunityStage.LOST));
        assertThrows(IllegalArgumentException.class, () -> workflows.amendOpportunity(ADMIN, 1, opportunityId,
                BigDecimal.ONE, LocalDate.of(2027, 5, 1)));
        assertEquals(4, workflows.opportunityHistory(VIEWER, 1, opportunityId).size());
        assertEquals(1, workflows.searchOpportunities(VIEWER, 1, "kitchen", OpportunityStage.WON, 0, 1)
                .entries().size());
        assertThrows(SecurityException.class, () -> workflows.changeOpportunityStage(
                VIEWER, 1, opportunityId, OpportunityStage.LOST));
        assertThrows(IllegalArgumentException.class, () -> workflows.opportunity(VIEWER, 2, opportunityId));
        assertThrows(IllegalArgumentException.class, () -> workflows.searchOpportunities(
                VIEWER, 1, "", null, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> workflows.changeOpportunityStage(
                ADMIN, 1, opportunityId, null));
        long lostId = workflows.createOpportunity(ADMIN, 1, accountId, "OPP-LOST", "Not proceeding",
                BigDecimal.ZERO, LocalDate.of(2027, 5, 31));
        workflows.changeOpportunityStage(ADMIN, 1, lostId, OpportunityStage.LOST);
        assertThrows(IllegalArgumentException.class, () -> workflows.changeOpportunityStage(
                ADMIN, 1, lostId, OpportunityStage.WON));
        assertThrows(IllegalArgumentException.class, () -> workflows.amendOpportunity(
                ADMIN, 1, lostId, BigDecimal.ONE, LocalDate.of(2027, 6, 30)));
        assertThrows(IllegalArgumentException.class, () -> workflows.amendOpportunity(
                ADMIN, 1, opportunityId, null, LocalDate.of(2027, 6, 30)));
        assertThrows(IllegalArgumentException.class, () -> workflows.amendOpportunity(
                ADMIN, 1, opportunityId, BigDecimal.ONE, null));
    }

    /** Exercises follow-up validation, immutable status history, filtering and terminal activity outcomes. */
    @Test
    @Transactional
    void activityTimelineAndFollowUpLifecycle() {
        long accountId = crm.createAccount(ADMIN, 1, "CRM-ACTIVITY", "Activity Account",
                AccountType.ORGANIZATION, null, null, null);
        assertThrows(IllegalArgumentException.class, () -> workflows.recordActivity(ADMIN, 1, accountId, null, null,
                ActivityType.FOLLOW_UP, "Call back", "", null, null));
        assertThrows(IllegalArgumentException.class, () -> workflows.recordActivity(ADMIN, 1, null, null, null,
                ActivityType.NOTE, "No owner", "", null, null));
        assertThrows(IllegalArgumentException.class, () -> workflows.recordActivity(ADMIN, 1, accountId, 1L, null,
                ActivityType.TASK, "Bad owner", "", null, null));
        assertThrows(IllegalArgumentException.class, () -> workflows.recordActivity(ADMIN, 1, accountId, null, null,
                ActivityType.TASK, "Bad dates", "", LocalDate.of(2027, 5, 10), LocalDate.of(2027, 5, 9)));

        long activityId = workflows.recordActivity(ADMIN, 1, accountId, null, null,
                ActivityType.FOLLOW_UP, "Confirm delivery window", "Call remains a local note",
                LocalDate.of(2027, 5, 10), LocalDate.of(2027, 5, 12));
        assertEquals(ActivityStatus.OPEN, workflows.searchActivities(VIEWER, 1, "delivery", accountId,
                ActivityStatus.OPEN, 0, 10).entries().getFirst().status());
        assertEquals(1, workflows.activityHistory(VIEWER, 1, activityId).size());
        assertThrows(SecurityException.class, () -> workflows.recordActivity(VIEWER, 1, accountId, null, null,
                ActivityType.NOTE, "Denied", "", null, null));
        assertThrows(IllegalArgumentException.class, () -> workflows.searchActivities(VIEWER, 1, "",
                99999L, null, 0, 10));

        workflows.completeActivity(ADMIN, 1, activityId);
        workflows.completeActivity(ADMIN, 1, activityId);
        assertEquals(2, workflows.activityHistory(VIEWER, 1, activityId).size());
        assertEquals(ActivityStatus.COMPLETED, workflows.searchActivities(VIEWER, 1, "", accountId,
                ActivityStatus.COMPLETED, 0, 10).entries().getFirst().status());
        assertThrows(IllegalArgumentException.class, () -> workflows.cancelActivity(ADMIN, 1, activityId));

        long cancelledId = workflows.recordActivity(ADMIN, 1, accountId, null, null,
                ActivityType.TASK, "Prepare local note", "", null, null);
        workflows.cancelActivity(ADMIN, 1, cancelledId);
        assertEquals(ActivityStatus.CANCELLED, workflows.searchActivities(VIEWER, 1, "", accountId,
                ActivityStatus.CANCELLED, 0, 10).entries().getFirst().status());
        assertThrows(IllegalArgumentException.class,
                () -> workflows.searchActivities(VIEWER, 1, "x".repeat(101), null, null, 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> workflows.activityHistory(VIEWER, 1, 99999));
        long leadId = workflows.createLead(ADMIN, 1, "ACT-LEAD", "Activity Lead", "",
                AccountType.PERSON, "", "", "");
        long leadActivity = workflows.recordActivity(ADMIN, 1, null, leadId, null,
                ActivityType.NOTE, "Lead note", null, null, null);
        long opportunityId = workflows.createOpportunity(ADMIN, 1, accountId, "ACT-OPP", "Activity opportunity",
                BigDecimal.ZERO, LocalDate.of(2027, 8, 1));
        long opportunityActivity = workflows.recordActivity(ADMIN, 1, null, null, opportunityId,
                ActivityType.CALL, "Opportunity call note", "", null, null);
        assertEquals(leadId, workflows.searchActivities(VIEWER, 1, "Lead note", null, null, 0, 10)
                .entries().getFirst().leadId());
        assertEquals(opportunityId, workflows.searchActivities(VIEWER, 1, "Opportunity call", null, null, 0, 10)
                .entries().getFirst().opportunityId());
        assertNotNull(workflows.activityHistory(VIEWER, 1, leadActivity));
        assertNotNull(workflows.activityHistory(VIEWER, 1, opportunityActivity));
    }

    /** Maintains territory and campaign lifecycle, consent-gated snapshots and append-only notes. */
    @Test
    @Transactional
    void territoriesCampaignSegmentsAndNotes() {
        long accountId = crm.createAccount(ADMIN, 1, "CRM-CONSENTED", "Consented Account",
                AccountType.ORGANIZATION, null, null, null);
        long noConsentId = crm.createAccount(ADMIN, 1, "CRM-NO-CONSENT", "No Consent",
                AccountType.PERSON, null, null, null);
        crm.setAccountMarketingConsent(ADMIN, 1, accountId, true);
        long territoryId = workflows.createTerritory(ADMIN, 1, "T-SOUTH", "Southern Region");
        assertEquals(1, workflows.searchTerritories(VIEWER, 1, "south", true, 0, 1).entries().size());
        assertThrows(IllegalArgumentException.class, () -> workflows.createTerritory(
                ADMIN, 1, "T-SOUTH", "Duplicate"));
        workflows.assignTerritory(ADMIN, 1, accountId, territoryId);
        workflows.setTerritoryActive(ADMIN, 1, territoryId, false);
        assertEquals(2, workflows.territoryHistory(VIEWER, 1, territoryId).size());
        assertThrows(IllegalArgumentException.class,
                () -> workflows.assignTerritory(ADMIN, 1, noConsentId, territoryId));
        assertThrows(IllegalArgumentException.class,
                () -> workflows.assignTerritory(ADMIN, 1, noConsentId, 99999L));
        workflows.assignTerritory(ADMIN, 1, accountId, null);
        assertNull(workflows.accountTerritory(VIEWER, 1, accountId));
        assertEquals(2, workflows.territoryAssignmentHistory(VIEWER, 1, accountId).size());
        assertThrows(SecurityException.class,
                () -> workflows.createTerritory(VIEWER, 1, "T-DENIED", "Denied"));

        long draft = workflows.createCampaign(ADMIN, 1, "CMP-01", "Consent review",
                AccountType.ORGANIZATION);
        assertEquals(CampaignStatus.DRAFT, workflows.campaign(VIEWER, 1, draft).status());
        var preview = workflows.previewCampaignSegment(VIEWER, 1, draft, "", 0, 10);
        assertEquals(1, preview.entries().size());
        assertEquals("CRM-CONSENTED", preview.entries().getFirst().accountReference());
        assertTrue(workflows.campaignMembers(VIEWER, 1, draft, "", 0, 10).entries().isEmpty());
        workflows.activateCampaign(ADMIN, 1, draft);
        workflows.activateCampaign(ADMIN, 1, draft);
        assertEquals(1, workflows.campaign(VIEWER, 1, draft).memberCount());
        assertEquals(1, workflows.searchCampaigns(VIEWER, 1, "", CampaignStatus.ACTIVE, 0, 1)
                .entries().size());
        assertEquals(1, workflows.previewCampaignSegment(VIEWER, 1, draft, "", 0, 10).entries().size());
        long allTypes = workflows.createCampaign(ADMIN, 1, "CMP-ALL", "Any consented account", null);
        workflows.activateCampaign(ADMIN, 1, allTypes);
        assertEquals(1, workflows.campaignMembers(VIEWER, 1, allTypes, "", 0, 10).entries().size());
        long closedDraft = workflows.createCampaign(ADMIN, 1, "CMP-CLOSED-DRAFT", "Unused draft", null);
        workflows.closeCampaign(ADMIN, 1, closedDraft);
        assertEquals(CampaignStatus.CLOSED, workflows.campaign(VIEWER, 1, closedDraft).status());
        crm.setAccountMarketingConsent(ADMIN, 1, accountId, false);
        assertEquals(1, workflows.campaignMembers(VIEWER, 1, draft, "", 0, 10).entries().size());
        assertEquals(2, workflows.campaignHistory(VIEWER, 1, draft).size());
        workflows.closeCampaign(ADMIN, 1, draft);
        workflows.closeCampaign(ADMIN, 1, draft);
        workflows.closeCampaign(ADMIN, 1, allTypes);
        assertEquals(CampaignStatus.CLOSED, workflows.campaign(VIEWER, 1, draft).status());
        assertEquals(1, workflows.searchCampaigns(VIEWER, 1, "", CampaignStatus.CLOSED, 0, 1)
                .entries().size());
        assertThrows(IllegalArgumentException.class, () -> workflows.activateCampaign(ADMIN, 1, draft));
        assertThrows(IllegalArgumentException.class, () -> workflows.createCampaign(
                ADMIN, 1, "CMP-01", "Duplicate", null));
        assertThrows(SecurityException.class,
                () -> workflows.createCampaign(VIEWER, 1, "CMP-DENIED", "Denied", null));

        long noteId = workflows.addAccountNote(ADMIN, 1, accountId, "Keep the original delivery estimate.");
        workflows.addAccountNote(ADMIN, 1, accountId, "Review the installation plan.");
        assertNotNull(noteId);
        assertEquals(1, workflows.accountNotes(VIEWER, 1, accountId, "", 0, 1).entries().size());
        assertTrue(workflows.accountNotes(VIEWER, 1, accountId, "", 0, 1).hasNext());
        assertEquals("Review the installation plan.",
                workflows.accountNotes(VIEWER, 1, accountId, "INSTALLATION", 0, 10).entries().getFirst().text());
        assertEquals(0, workflows.accountNotes(VIEWER, 1, noConsentId, "", 0, 10).entries().size());
        assertThrows(IllegalArgumentException.class,
                () -> workflows.addAccountNote(ADMIN, 1, accountId, " "));
    }
}
