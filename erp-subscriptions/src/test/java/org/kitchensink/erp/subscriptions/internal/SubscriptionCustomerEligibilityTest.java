// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.subscriptions.internal;

import org.junit.jupiter.api.Test;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks subscription customer eligibility against real CRM records.
 */
@SpringBootTest(classes = SubscriptionTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:subscriptions_eligibility_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/subscriptions/db/migration",
        "spring.aop.proxy-target-class=false"
})
class SubscriptionCustomerEligibilityTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate START = LocalDate.of(2026, 5, 15);

    @Autowired
    private SubscriptionService subscriptions;
    @Autowired
    private PlatformService platform;
    @Autowired
    private CrmService crm;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @Transactional
    void customerOnlyAndDualAccountsCanStartContracts() {
        long customerOnly = crm.createAccount(ADMIN, 1, "SUB-ELIG-CUSTOMER",
                "Customer only", AccountType.ORGANIZATION, null, "CUST-ONLY", null);
        long dual = crm.createAccount(ADMIN, 1, "SUB-ELIG-DUAL",
                "Customer and supplier", AccountType.ORGANIZATION, null, "CUST-DUAL", "SUP-DUAL");
        long plan = plan("SUB-ELIG-PLAN");

        long customerContract = subscriptions.createContract(ADMIN, 1, "SUB-ELIG-CUSTOMER-CONTRACT",
                customerOnly, plan, START);
        long dualContract = subscriptions.createContract(ADMIN, 1, "SUB-ELIG-DUAL-CONTRACT",
                dual, plan, START);

        assertEquals(customerContract, subscriptions.contract(ADMIN, 1, customerContract)
                .id());
        assertEquals(dualContract, subscriptions.contract(ADMIN, 1, dualContract)
                .id());
    }

    @Test
    @Transactional
    void rejectedAccountsCreateNoContractRateOrHistory() {
        long supplierOnly = crm.createAccount(ADMIN, 1, "SUB-ELIG-SUPPLIER",
                "Supplier only", AccountType.ORGANIZATION, null, null, "SUP-ONLY");
        long mergedSource = crm.createAccount(ADMIN, 1, "SUB-ELIG-MERGED-SOURCE",
                "Merged source", AccountType.ORGANIZATION, null, "CUST-MERGED-SOURCE", null);
        long mergedTarget = crm.createAccount(ADMIN, 1, "SUB-ELIG-MERGED-TARGET",
                "Merged target", AccountType.ORGANIZATION, null, "CUST-MERGED-TARGET", null);
        crm.mergeAccounts(ADMIN, 1, mergedSource, mergedTarget);
        long plan = plan("SUB-ELIG-REJECT-PLAN");
        int beforeContracts = count("SELECT COUNT(*) FROM subscription_contract");
        int beforeRates = count("SELECT COUNT(*) FROM subscription_contract_rate");
        int beforeHistory = count("SELECT COUNT(*) FROM subscription_history");

        IllegalArgumentException supplier = assertThrows(IllegalArgumentException.class,
                () -> subscriptions.createContract(ADMIN, 1, "SUB-ELIG-SUPPLIER-CONTRACT",
                        supplierOnly, plan, START));
        assertTrue(supplier.getMessage().contains("customer identifier"));
        IllegalArgumentException merged = assertThrows(IllegalArgumentException.class,
                () -> subscriptions.createContract(ADMIN, 1, "SUB-ELIG-MERGED-CONTRACT",
                        mergedSource, plan, START));
        assertTrue(merged.getMessage().contains("Merged"));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.createContract(ADMIN, 1, "SUB-ELIG-MISSING-CONTRACT",
                        999_999, plan, START));

        platform.createLegalEntity(ADMIN, "SUB-ELIG-OTHER", "Eligibility other", "EUR");
        long otherEntity = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals("SUB-ELIG-OTHER"))
                .findFirst()
                .orElseThrow()
                .id();
        long otherAccount = crm.createAccount(ADMIN, otherEntity, "SUB-ELIG-FOREIGN",
                "Foreign account", AccountType.ORGANIZATION, null, "CUST-FOREIGN", null);
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.createContract(ADMIN, 1, "SUB-ELIG-FOREIGN-CONTRACT",
                        otherAccount, plan, START));

        assertEquals(beforeContracts, count("SELECT COUNT(*) FROM subscription_contract"));
        assertEquals(beforeRates, count("SELECT COUNT(*) FROM subscription_contract_rate"));
        assertEquals(beforeHistory, count("SELECT COUNT(*) FROM subscription_history"));
    }

    @Test
    @Transactional
    void exactRetrySurvivesMergeAndChangedTermsStillFail() {
        long account = crm.createAccount(ADMIN, 1, "SUB-ELIG-RETRY-SOURCE",
                "Retry source", AccountType.ORGANIZATION, null, "CUST-RETRY-SOURCE", null);
        long target = crm.createAccount(ADMIN, 1, "SUB-ELIG-RETRY-TARGET",
                "Retry target", AccountType.ORGANIZATION, null, "CUST-RETRY-TARGET", null);
        long plan = plan("SUB-ELIG-RETRY-PLAN");
        long contract = subscriptions.createContract(ADMIN, 1, "SUB-ELIG-RETRY-CONTRACT",
                account, plan, START);

        crm.mergeAccounts(ADMIN, 1, account, target);

        assertEquals(contract, subscriptions.createContract(ADMIN, 1, "SUB-ELIG-RETRY-CONTRACT",
                account, plan, START));
        assertEquals(contract, subscriptions.contract(ADMIN, 1, contract).id());
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.createContract(ADMIN, 1, "SUB-ELIG-RETRY-CONTRACT",
                        account, plan, START.plusDays(1)));
        assertEquals(1, count("SELECT COUNT(*) FROM subscription_contract "
                + "WHERE entity_id = 1 AND reference = 'SUB-ELIG-RETRY-CONTRACT'"));
        assertEquals(1, subscriptions.rateHistory(ADMIN, 1, contract).size());
        assertTrue(subscriptions.history(ADMIN, 1, contract).stream()
                .anyMatch(event -> event.eventType().equals("CREATED")));
    }

    private long plan(String code) {
        return subscriptions.createPlan(ADMIN, 1, code, "Eligibility plan",
                new BigDecimal("31.00"), "EUR", new BigDecimal("10"),
                new BigDecimal("2.50"), BigDecimal.ZERO);
    }

    private int count(String sql) {
        return jdbc.queryForObject(sql, Integer.class);
    }
}
