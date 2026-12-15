// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.projects.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Independently checks that project creation cannot reference another entity's customer. */
@SpringBootTest(classes = ProjectsTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:projects_qa_customer_entity_isolation;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/projects/db/migration",
        "spring.aop.proxy-target-class=false"
})
class ProjectsQaCrossEntityCustomerIsolationTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate START = LocalDate.of(2028, 2, 1);
    private static final LocalDate END = LocalDate.of(2028, 11, 30);

    @Autowired private ProjectsService projects;
    @Autowired private CrmService crm;
    @Autowired private PlatformService platform;

    /** A foreign customer is rejected without project or audit writes in either entity. */
    @Test
    void projectCannotBeCreatedWithCustomerFromAnotherEntity() {
        long localEntityId = newEntity();
        long foreignEntityId = newEntity();
        long foreignCustomerId = createCustomer(foreignEntityId);
        String projectReference = reference("QA-PRJ");
        int auditCountBefore = platform.audit(ADMIN).size();

        assertThrows(IllegalArgumentException.class, () -> projects.createProject(ADMIN, localEntityId,
                projectReference, "QA cross-entity project", foreignCustomerId, START, END,
                new BigDecimal("100.00"), "qa-cross-entity-project:" + UUID.randomUUID()));

        assertTrue(projects.searchProjects(ADMIN, localEntityId, projectReference, null, 0, 10)
                .entries().isEmpty());
        assertTrue(projects.searchProjects(ADMIN, foreignEntityId, projectReference, null, 0, 10)
                .entries().isEmpty());
        assertEquals(auditCountBefore, platform.audit(ADMIN).size());
    }

    private long createCustomer(long entityId) {
        String customerReference = reference("QA-CUS");
        return crm.createAccount(ADMIN, entityId, customerReference, "QA foreign Projects customer",
                AccountType.ORGANIZATION, null, customerReference + "-ID", null);
    }

    private long newEntity() {
        String code = "QA-PRJ-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        platform.createLegalEntity(ADMIN, code, "QA Projects isolation entity", "EUR");
        return platform.searchLegalEntities(ADMIN, code, 0, 10).entries().getFirst().id();
    }

    private static String reference(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}