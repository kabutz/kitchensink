// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.util.HashSet;
import java.util.List;
import java.util.SplittableRandom;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.crm.api.AccountType;

import static org.junit.jupiter.api.Assertions.*;

/** REQ-0002-R6, R8, R15: the pure content classes are deterministic, varied, unique and free of filler. */
class DemoContentTest {
    @Test
    void everyCompanyHasSixCategoriesAndTheSmallestSizeUsesAllOfThem() {
        for (int company = 0; company < 3; company++) {
            assertEquals(6, DemoProductContent.categories(company).size());
            var products = DemoProductContent.products(company, 22, new SplittableRandom(1));
            assertEquals(6, products.stream().map(DemoProductContent.Product::category).distinct().count(), "company " + company);
        }
    }

    @Test
    void leadingProductsAreFixedAndSoldByTheEach() {
        for (int company = 0; company < 3; company++) {
            var products = DemoProductContent.products(company, 60, new SplittableRandom(7));
            assertTrue(products.subList(0, DemoProductContent.EACH_ONLY_PREFIX).stream().allMatch(p -> p.unit().equals("EA")));
            assertEquals(products.subList(0, 5), DemoProductContent.products(company, 60, new SplittableRandom(99)).subList(0, 5));
        }
        var manufacturer = DemoProductContent.products(0, 5, new SplittableRandom(1));
        assertEquals("Brushed Steel Single-Bowl Kitchen Sink", manufacturer.get(0).name());
        assertEquals(new java.math.BigDecimal("189"), manufacturer.get(0).tradePrice().stripTrailingZeros());
        assertTrue(manufacturer.get(3).name().startsWith("Valve Cartridge"));
        assertTrue(manufacturer.get(4).name().startsWith("Silicone Seal Kit"));
    }

    @Test
    void productNamesAreUniqueBelievableAndUnitsVary() {
        for (int company = 0; company < 3; company++) {
            var products = DemoProductContent.products(company, 1_400, new SplittableRandom(3));
            assertEquals(1_400, products.stream().map(DemoProductContent.Product::name).distinct().count());
            assertTrue(products.stream().noneMatch(p -> p.name().contains("model ") || p.name().contains("Fictional") || p.description().isBlank()));
            assertTrue(products.stream().allMatch(p -> p.tradePrice().signum() > 0 && p.tradePrice().scale() == 2));
        }
        assertTrue(DemoProductContent.products(0, 200, new SplittableRandom(3)).stream()
                .anyMatch(p -> p.unit().equals("KG") || p.unit().equals("M")));
    }

    @Test
    void sameGeneratorSeedGivesSameContent() {
        assertEquals(DemoProductContent.products(1, 300, new SplittableRandom(5)),
                DemoProductContent.products(1, 300, new SplittableRandom(5)));
        assertEquals(DemoPartyContent.customers(2, 300, new SplittableRandom(5)),
                DemoPartyContent.customers(2, 300, new SplittableRandom(5)));
        assertEquals(DemoPartyContent.employees(0, 50, new SplittableRandom(5)),
                DemoPartyContent.employees(0, 50, new SplittableRandom(5)));
        assertNotEquals(DemoPartyContent.customers(1, 30, new SplittableRandom(5)),
                DemoPartyContent.customers(1, 30, new SplittableRandom(6)));
    }

    @Test
    void partiesAreUniqueFictionalAndHaveNoNumberedFiller() {
        for (int company = 0; company < 3; company++) {
            var customers = DemoPartyContent.customers(company, 900, new SplittableRandom(11));
            var suppliers = DemoPartyContent.suppliers(company, 200, new SplittableRandom(11));
            assertEquals(900, customers.stream().map(DemoPartyContent.Party::name).distinct().count());
            assertEquals(200, suppliers.stream().map(DemoPartyContent.Party::name).distinct().count());
            assertTrue(customers.stream().noneMatch(c -> c.name().matches(".*\\d.*")), "customers, company " + company);
            assertTrue(suppliers.stream().noneMatch(s -> s.name().matches(".*\\d.*")), "suppliers, company " + company);
            assertTrue(suppliers.stream().allMatch(s -> s.type() == AccountType.ORGANIZATION));
            for (var party : List.copyOf(customers).subList(0, 50)) {
                assertTrue(party.email().endsWith(".example.invalid"), party.email());
                assertTrue(party.email().matches("[a-z0-9.@-]+"), party.email());
            }
            assertEquals(company == 2 ? AccountType.PERSON : AccountType.ORGANIZATION, customers.getFirst().type());
        }
    }

    @Test
    void employeesHaveNamesAndRoles() {
        var staff = DemoPartyContent.employees(1, 40, new SplittableRandom(2));
        assertEquals(40, staff.stream().map(DemoPartyContent.Employee::displayName).distinct().count());
        assertTrue(staff.stream().allMatch(e -> e.displayName().endsWith(" — " + e.role())));
        assertTrue(staff.stream().map(DemoPartyContent.Employee::role).distinct().count() >= 5);
    }

    @Test
    void aMinorityOfCustomersIsDrawnForMostOfTheVolume() {
        SplittableRandom random = new SplittableRandom(42);
        int customers = 800;
        int keyAccounts = DemoPartyContent.keyAccountCount(customers);
        assertEquals(160, keyAccounts);
        assertEquals(1, DemoPartyContent.keyAccountCount(3));
        long inKeyAccounts = IntStream.range(0, 10_000).filter(i -> DemoPartyContent.pick(random, customers) < keyAccounts).count();
        assertTrue(inKeyAccounts > 6_000 && inKeyAccounts < 7_400, "key-account share " + inKeyAccounts);
        assertTrue(IntStream.range(0, 1_000).allMatch(i -> DemoPartyContent.pick(random, 1) == 0));
        assertEquals(new HashSet<>(List.of(0)), new HashSet<>(IntStream.range(0, 50).map(i -> DemoPartyContent.pick(random, 1)).boxed().toList()));
    }
}
