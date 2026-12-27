// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.api;
import java.time.LocalDate;
import java.util.List;
/**
 * Immutable completed seed manifest; counts are records created, not current live balances.
 * {@code referenceDate} is the end date of the 24-month history.
 * @param salesOrders direct Sales orders created by the recipe
 * @param receivableInvoices posted non-Subscription customer invoices created by the recipe
 * @param receivablePayments posted customer payments created by the recipe
 * @param payableInvoices posted purchase-order supplier invoices created by the recipe
 * @param payablePayments executed supplier payments created by the recipe
 * @param subscriptions customer contracts created by the recipe
 * @param subscriptionInvoices posted subscription invoices created through Workflow
 * @param subscriptionPayments allocated Receivables payments for subscription invoices
 * @param fixedAssets registered and capitalized fixed assets created by the recipe
 * @param salesReturns approved Sales return authorizations
 * @param fulfillmentReturns received Fulfillment return receipts
 * @param customerReturnDispositions posted Workflow customer-return dispositions
 * @param receivableCredits posted Receivables credit notes
 * @param receivableRefunds posted allocated-payment refunds
 * @param serviceTickets Service tickets created by the recipe
 * @param productionOrders date-bounded Manufacturing orders created by the recipe
 */
public record DemoRun(String version, DemoProfile profile, LocalDate referenceDate, String fingerprint,
                      int entities, int skus, int customers, int suppliers, int warehouses,
                      int storeLocations, int movements, int purchaseOrders, int salesOrders,
                      int receivableInvoices, int receivablePayments, int payableInvoices,
                      int payablePayments, int subscriptions, int subscriptionInvoices, int subscriptionPayments,
                      int fixedAssets, int salesReturns, int fulfillmentReturns, int customerReturnDispositions,
                      int receivableCredits, int receivableRefunds, int serviceTickets, int productionOrders,
                      List<DemoScenario> scenarios) {
    /** Retains the manifest constructor before production-order counts were added. */
    public DemoRun(String version, DemoProfile profile, LocalDate referenceDate, String fingerprint,
                   int entities, int skus, int customers, int suppliers, int warehouses,
                   int storeLocations, int movements, int purchaseOrders, int salesOrders,
                   int receivableInvoices, int receivablePayments, int payableInvoices,
                   int payablePayments, int subscriptions, int subscriptionInvoices, int subscriptionPayments,
                   int fixedAssets, int salesReturns, int fulfillmentReturns, int customerReturnDispositions,
                   int receivableCredits, int receivableRefunds, int serviceTickets,
                   List<DemoScenario> scenarios) {
        this(version, profile, referenceDate, fingerprint, entities, skus, customers, suppliers, warehouses,
                storeLocations, movements, purchaseOrders, salesOrders, receivableInvoices, receivablePayments,
                payableInvoices, payablePayments, subscriptions, subscriptionInvoices, subscriptionPayments,
                fixedAssets, salesReturns, fulfillmentReturns, customerReturnDispositions, receivableCredits,
                receivableRefunds, serviceTickets, 0, scenarios);
    }
    /** Retains the manifest constructor before Service ticket counts were added. */
    public DemoRun(String version, DemoProfile profile, LocalDate referenceDate, String fingerprint,
                   int entities, int skus, int customers, int suppliers, int warehouses,
                   int storeLocations, int movements, int purchaseOrders, int salesOrders,
                   int receivableInvoices, int receivablePayments, int payableInvoices,
                   int payablePayments, int subscriptions, int subscriptionInvoices, int subscriptionPayments,
                   int fixedAssets, int salesReturns, int fulfillmentReturns, int customerReturnDispositions,
                   int receivableCredits, int receivableRefunds, List<DemoScenario> scenarios) {
        this(version, profile, referenceDate, fingerprint, entities, skus, customers, suppliers, warehouses,
                storeLocations, movements, purchaseOrders, salesOrders, receivableInvoices, receivablePayments,
                payableInvoices, payablePayments, subscriptions, subscriptionInvoices, subscriptionPayments,
                fixedAssets, salesReturns, fulfillmentReturns, customerReturnDispositions, receivableCredits,
                receivableRefunds, 0, scenarios);
    }
    /** Retains the manifest constructor before customer-return counts were added. */
    public DemoRun(String version, DemoProfile profile, LocalDate referenceDate, String fingerprint,
                   int entities, int skus, int customers, int suppliers, int warehouses,
                   int storeLocations, int movements, int purchaseOrders, int salesOrders,
                   int receivableInvoices, int receivablePayments, int payableInvoices,
                   int payablePayments, int subscriptions, int subscriptionInvoices, int subscriptionPayments,
                   int fixedAssets, List<DemoScenario> scenarios) {
        this(version, profile, referenceDate, fingerprint, entities, skus, customers, suppliers, warehouses,
                storeLocations, movements, purchaseOrders, salesOrders, receivableInvoices, receivablePayments,
                payableInvoices, payablePayments, subscriptions, subscriptionInvoices, subscriptionPayments,
                fixedAssets, 0, 0, 0, 0, 0, scenarios);
    }

    /** Retains the manifest constructor before subscription counts were added. */
    public DemoRun(String version, DemoProfile profile, LocalDate referenceDate, String fingerprint,
                   int entities, int skus, int customers, int suppliers, int warehouses,
                   int storeLocations, int movements, int purchaseOrders, int salesOrders,
                   int receivableInvoices, int receivablePayments, int payableInvoices,
                   int payablePayments, int fixedAssets, List<DemoScenario> scenarios) {
        this(version, profile, referenceDate, fingerprint, entities, skus, customers, suppliers, warehouses,
                storeLocations, movements, purchaseOrders, salesOrders, receivableInvoices, receivablePayments,
                payableInvoices, payablePayments, 0, 0, 0, fixedAssets, 0, 0, 0, 0, 0, scenarios);
    }

    /** Retains the manifest constructor before fixed-asset counts were added. */
    public DemoRun(String version, DemoProfile profile, LocalDate referenceDate, String fingerprint,
                   int entities, int skus, int customers, int suppliers, int warehouses,
                   int storeLocations, int movements, int purchaseOrders, int salesOrders,
                   int receivableInvoices, int receivablePayments, int payableInvoices,
                   int payablePayments, List<DemoScenario> scenarios) {
        this(version, profile, referenceDate, fingerprint, entities, skus, customers, suppliers, warehouses,
                storeLocations, movements, purchaseOrders, salesOrders, receivableInvoices, receivablePayments,
                payableInvoices, payablePayments, 0, 0, 0, 0, 0, 0, 0, 0, 0, scenarios);
    }
    /** Retains the transaction-count constructor used before supplier invoice and payment counts were added. */
    public DemoRun(String version, DemoProfile profile, LocalDate referenceDate, String fingerprint,
                   int entities, int skus, int customers, int suppliers, int warehouses,
                   int storeLocations, int movements, int purchaseOrders, int salesOrders,
                   int receivableInvoices, int receivablePayments, List<DemoScenario> scenarios) {
        this(version, profile, referenceDate, fingerprint, entities, skus, customers, suppliers, warehouses,
                storeLocations, movements, purchaseOrders, salesOrders, receivableInvoices, receivablePayments,
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, scenarios);
    }

    /** Retains the original constructor for manifest readers without transaction-count fields. */
    public DemoRun(String version, DemoProfile profile, LocalDate referenceDate, String fingerprint,
                   int entities, int skus, int customers, int suppliers, int warehouses,
                   int storeLocations, int movements, int purchaseOrders, List<DemoScenario> scenarios) {
        this(version, profile, referenceDate, fingerprint, entities, skus, customers, suppliers, warehouses,
                storeLocations, movements, purchaseOrders, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                scenarios);
    }
    /** Defensively captures the scenario list. */
    public DemoRun { scenarios = List.copyOf(scenarios); }

    /** @return the last day of the history; no completed transaction is dated after it */
    public LocalDate endDate() { return referenceDate; }

    /** @return the first day of the 24-month history that ends on the end date */
    public LocalDate historyStartsOn() { return referenceDate.minusMonths(24).plusDays(1); }
}
