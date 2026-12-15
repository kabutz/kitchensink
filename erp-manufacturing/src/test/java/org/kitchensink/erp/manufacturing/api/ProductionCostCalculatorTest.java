// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.Currency;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Money;
import org.kitchensink.erp.foundation.api.Quantity;

class ProductionCostCalculatorTest {
    private static final Currency EUR = Currency.getInstance("EUR");
    private static final Currency GBP = Currency.getInstance("GBP");

    private final ProductionCostCalculator calculator = new ProductionCostCalculator();

    @Test
    void reconcilesPartialGoodAndScrapOutputAgainstCategoryStandards() {
        ProductionCostRequest request = request("10", "6.5", "0.5",
                input("40", "280"), input("12", "90"), input("8", "56"));

        ProductionCostReport report = calculator.calculate(request);

        assertDecimal("10", report.plannedOutput().amount());
        assertDecimal("6.5", report.goodOutput().amount());
        assertDecimal("0.5", report.scrappedOutput().amount());
        assertDecimal("3", report.unreportedPlannedOutput().amount());
        assertEquals("EA", report.unreportedPlannedOutput().unitCode());
        assertEquals(List.of(ProductionCostCategory.MATERIAL, ProductionCostCategory.LABOR,
                        ProductionCostCategory.OVERHEAD),
                report.lines().stream().map(ProductionCostLine::category).toList());
        assertDecimal("280", report.lines().getFirst().standardCost().amount());
        assertDecimal("280", report.lines().getFirst().actualCost().amount());
        assertDecimal("84", report.lines().get(1).standardCost().amount());
        assertDecimal("90", report.lines().get(1).actualCost().amount());
        assertDecimal("56", report.lines().get(2).standardCost().amount());
        assertDecimal("56", report.lines().get(2).actualCost().amount());
        assertMoney("420", report.standardCost());
        assertMoney("426", report.actualCost());
        assertMoney("6", report.variance());
    }

    @Test
    void preservesFractionalMoneyAndReportsFavorableVarianceWithoutRounding() {
        ProductionCostReport report = calculator.calculate(request("3", "1.5", "0",
                input("0.333", "0.4"), input("1.005", "1.5"), input("0", "0")));

        assertMoney("0.4995", report.lines().get(0).standardCost());
        assertMoney("1.5075", report.lines().get(1).standardCost());
        assertMoney("2.007", report.standardCost());
        assertMoney("1.9", report.actualCost());
        assertMoney("-0.107", report.variance());
        assertDecimal("1.5", report.unreportedPlannedOutput().amount());
    }

    @Test
    void includesAllScrapInCostStandardAndKeepsReportCollectionsImmutable() {
        ProductionCostReport report = calculator.calculate(request("2", "0", "2",
                input("5", "12"), input("1", "3"), input("2", "5")));

        assertDecimal("0", report.goodOutput().amount());
        assertDecimal("2", report.scrappedOutput().amount());
        assertDecimal("0", report.unreportedPlannedOutput().amount());
        assertMoney("16", report.standardCost());
        assertMoney("20", report.actualCost());
        assertMoney("4", report.variance());
        assertThrows(UnsupportedOperationException.class, () -> report.lines().clear());
    }

    @Test
    void rejectsInvalidOutputConservationUnitsAndReferences() {
        assertThrows(IllegalArgumentException.class,
                () -> request("0", "0", "0", input("1", "0"), input("1", "0"), input("1", "0")));
        assertThrows(IllegalArgumentException.class,
                () -> request("2", "0", "0", input("1", "0"), input("1", "0"), input("1", "0")));
        assertThrows(IllegalArgumentException.class,
                () -> request("2", "2", "1", input("1", "0"), input("1", "0"), input("1", "0")));
        assertThrows(IllegalArgumentException.class,
                () -> new ProductionCostRequest("  ", quantity("2", "EA"), quantity("1", "EA"),
                        quantity("0", "EA"), input("1", "0"), input("1", "0"), input("1", "0")));
        assertThrows(IllegalArgumentException.class,
                () -> new ProductionCostRequest("WO\n1", quantity("2", "EA"), quantity("1", "EA"),
                        quantity("0", "EA"), input("1", "0"), input("1", "0"), input("1", "0")));
        assertThrows(IllegalArgumentException.class,
                () -> new ProductionCostRequest("WO-1", quantity("2", "EA"), quantity("1", "KG"),
                        quantity("0", "KG"), input("1", "0"), input("1", "0"), input("1", "0")));
        assertThrows(IllegalArgumentException.class,
                () -> new ProductionCostRequest("WO-1", quantity("2", "EA"), quantity("1", "EA"),
                        quantity("0", "EA"), input("1", "0"), input("1", "0", GBP), input("1", "0")));
    }

    @Test
    void rejectsNegativeCostsAndMixedCurrencyWithinACategory() {
        assertThrows(IllegalArgumentException.class, () -> input("-0.01", "0"));
        assertThrows(IllegalArgumentException.class, () -> input("1", "-0.01"));
        assertThrows(IllegalArgumentException.class,
                () -> new ProductionCostInput(money("1", EUR), money("1", GBP)));
        assertThrows(IllegalArgumentException.class,
                () -> new ProductionCostLine(ProductionCostCategory.MATERIAL, money("-1", EUR),
                        money("0", EUR), money("1", EUR)));
        assertThrows(IllegalArgumentException.class,
                () -> new ProductionCostLine(ProductionCostCategory.MATERIAL, money("1", EUR),
                        money("2", EUR), money("0", EUR)));
    }

    @Test
    void reportRejectsBrokenQuantityAndCostConservation() {
        ProductionCostReport valid = calculator.calculate(request("2", "1", "0",
                input("1", "1"), input("1", "1"), input("1", "1")));

        assertThrows(IllegalArgumentException.class,
                () -> new ProductionCostReport("WO-1", valid.plannedOutput(), valid.goodOutput(),
                        valid.scrappedOutput(), quantity("0", "KG"), valid.lines(), valid.standardCost(),
                        valid.actualCost(), valid.variance()));
        assertThrows(IllegalArgumentException.class,
                () -> new ProductionCostReport("WO-1", valid.plannedOutput(), valid.goodOutput(),
                        valid.scrappedOutput(), quantity("0", "EA"), valid.lines(), valid.standardCost(),
                        valid.actualCost(), money("99", EUR)));
        assertThrows(IllegalArgumentException.class,
                () -> new ProductionCostReport("WO-1", valid.plannedOutput(), valid.goodOutput(),
                        valid.scrappedOutput(), quantity("0", "EA"), List.of(), valid.standardCost(),
                        valid.actualCost(), valid.variance()));
        assertThrows(IllegalArgumentException.class,
                () -> new ProductionCostReport("\u0001", valid.plannedOutput(), valid.goodOutput(),
                        valid.scrappedOutput(), quantity("1", "EA"), valid.lines(), valid.standardCost(),
                        valid.actualCost(), valid.variance()));
    }

    @Test
    void requiresAnExplicitRequest() {
        assertThrows(NullPointerException.class, () -> calculator.calculate(null));
    }

    private ProductionCostRequest request(String planned, String good, String scrap,
                                          ProductionCostInput material, ProductionCostInput labor,
                                          ProductionCostInput overhead) {
        return new ProductionCostRequest("WO-100", quantity(planned, "EA"), quantity(good, "EA"),
                quantity(scrap, "EA"), material, labor, overhead);
    }

    private ProductionCostInput input(String standardPerUnit, String actual) {
        return input(standardPerUnit, actual, EUR);
    }

    private ProductionCostInput input(String standardPerUnit, String actual, Currency currency) {
        return new ProductionCostInput(money(standardPerUnit, currency), money(actual, currency));
    }

    private Money money(String amount, Currency currency) {
        return new Money(new BigDecimal(amount), currency);
    }

    private Quantity quantity(String amount, String unitCode) {
        return new Quantity(new BigDecimal(amount), unitCode);
    }

    private void assertMoney(String expected, Money actual) {
        assertEquals(EUR, actual.currency());
        assertDecimal(expected, actual.amount());
    }

    private void assertDecimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }
}