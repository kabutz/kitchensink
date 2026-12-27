// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

/**
 * Actual records one part created. Parts report what they really created; nothing is padded to a target.
 * @param entities legal entities
 * @param skus SKUs
 * @param customers customer accounts
 * @param suppliers supplier accounts
 * @param warehouses warehouses
 * @param stores showroom locations
 * @param movements inventory movements
 * @param purchaseOrders purchase orders
 * @param salesOrders direct Sales orders
 * @param receivableInvoices posted non-Subscription customer invoices
 * @param receivablePayments posted customer payments
 * @param payableInvoices posted purchase-order supplier invoices
 * @param payablePayments executed supplier payments
 * @param subscriptions customer contracts created by the recipe
 * @param subscriptionInvoices posted subscription invoices created through Workflow
 * @param subscriptionPayments allocated Receivables payments for subscription invoices
 * @param fixedAssets registered and capitalized fixed assets
 * @param salesReturns approved Sales return authorizations
 * @param fulfillmentReturns received Fulfillment return receipts
 * @param customerReturnDispositions posted Workflow return dispositions
 * @param receivableCredits posted Receivables credit notes
 * @param receivableRefunds posted allocated-payment refunds
 * @param serviceTickets date-bounded Service tickets
 * @param productionOrders date-bounded Manufacturing orders
 * @param items other records, for progress only
 */
public record DemoCounts(int entities, int skus, int customers, int suppliers, int warehouses, int stores,
                         int movements, int purchaseOrders, int salesOrders, int receivableInvoices,
                         int receivablePayments, int payableInvoices, int payablePayments, int subscriptions,
                         int subscriptionInvoices, int subscriptionPayments, int fixedAssets, int salesReturns,
                         int fulfillmentReturns, int customerReturnDispositions, int receivableCredits,
                         int receivableRefunds, int serviceTickets, int productionOrders, int items) {
    /** Retains the part-count constructor before production-order counts were added. */
    public DemoCounts(int entities, int skus, int customers, int suppliers, int warehouses, int stores,
                      int movements, int purchaseOrders, int salesOrders, int receivableInvoices,
                      int receivablePayments, int payableInvoices, int payablePayments, int subscriptions,
                      int subscriptionInvoices, int subscriptionPayments, int fixedAssets, int salesReturns,
                      int fulfillmentReturns, int customerReturnDispositions, int receivableCredits,
                      int receivableRefunds, int serviceTickets, int items) {
        this(entities, skus, customers, suppliers, warehouses, stores, movements, purchaseOrders, salesOrders,
                receivableInvoices, receivablePayments, payableInvoices, payablePayments, subscriptions,
                subscriptionInvoices, subscriptionPayments, fixedAssets, salesReturns, fulfillmentReturns,
                customerReturnDispositions, receivableCredits, receivableRefunds, serviceTickets, 0, items);
    }
    /** Retains the manifest constructor before Service ticket counts were added. */
    public DemoCounts(int entities, int skus, int customers, int suppliers, int warehouses, int stores,
                      int movements, int purchaseOrders, int salesOrders, int receivableInvoices,
                      int receivablePayments, int payableInvoices, int payablePayments, int subscriptions,
                      int subscriptionInvoices, int subscriptionPayments, int fixedAssets, int salesReturns,
                      int fulfillmentReturns, int customerReturnDispositions, int receivableCredits,
                      int receivableRefunds, int items) {
        this(entities, skus, customers, suppliers, warehouses, stores, movements, purchaseOrders, salesOrders,
                receivableInvoices, receivablePayments, payableInvoices, payablePayments, subscriptions,
                subscriptionInvoices, subscriptionPayments, fixedAssets, salesReturns, fulfillmentReturns,
                customerReturnDispositions, receivableCredits, receivableRefunds, 0, items);
    }
    /** Retains the manifest constructor before customer-return counts were added.
     * @param entities legal entities
     * @param skus SKUs
     * @param customers customer accounts
     * @param suppliers supplier accounts
     * @param warehouses warehouses
     * @param stores showroom locations
     * @param movements inventory movements
     * @param purchaseOrders purchase orders
     * @param salesOrders direct Sales orders
     * @param receivableInvoices posted non-Subscription customer invoices
     * @param receivablePayments posted customer payments
     * @param payableInvoices posted purchase-order supplier invoices
     * @param payablePayments executed supplier payments
     * @param subscriptions customer contracts
     * @param subscriptionInvoices posted subscription invoices
     * @param subscriptionPayments allocated subscription payments
     * @param fixedAssets registered fixed assets
     * @param items other records, for progress only
     */
    public DemoCounts(int entities, int skus, int customers, int suppliers, int warehouses, int stores,
                      int movements, int purchaseOrders, int salesOrders, int receivableInvoices,
                      int receivablePayments, int payableInvoices, int payablePayments, int subscriptions,
                      int subscriptionInvoices, int subscriptionPayments, int fixedAssets, int items) {
        this(entities, skus, customers, suppliers, warehouses, stores, movements, purchaseOrders, salesOrders,
                receivableInvoices, receivablePayments, payableInvoices, payablePayments, subscriptions,
                subscriptionInvoices, subscriptionPayments, fixedAssets, 0, 0, 0, 0, 0, items);
    }

    /** Retains the fixed-asset constructor before subscription counts were added. */
    public DemoCounts(int entities, int skus, int customers, int suppliers, int warehouses, int stores,
                      int movements, int purchaseOrders, int salesOrders, int receivableInvoices,
                      int receivablePayments, int payableInvoices, int payablePayments, int fixedAssets, int items) {
        this(entities, skus, customers, suppliers, warehouses, stores, movements, purchaseOrders, salesOrders,
                receivableInvoices, receivablePayments, payableInvoices, payablePayments, 0, 0, 0, fixedAssets,
                0, 0, 0, 0, 0, items);
    }

    /** Retains the supplier-invoice and payment constructor before fixed-asset counts were added. */
    public DemoCounts(int entities, int skus, int customers, int suppliers, int warehouses, int stores,
                      int movements, int purchaseOrders, int salesOrders, int receivableInvoices,
                      int receivablePayments, int payableInvoices, int payablePayments, int items) {
        this(entities, skus, customers, suppliers, warehouses, stores, movements, purchaseOrders, salesOrders,
                receivableInvoices, receivablePayments, payableInvoices, payablePayments, 0, 0, 0, 0,
                0, 0, 0, 0, 0, items);
    }

    /** Retains the transaction-count constructor used before supplier invoices and payments were counted. */
    public DemoCounts(int entities, int skus, int customers, int suppliers, int warehouses, int stores,
                      int movements, int purchaseOrders, int salesOrders, int receivableInvoices,
                      int receivablePayments, int items) {
        this(entities, skus, customers, suppliers, warehouses, stores, movements, purchaseOrders, salesOrders,
                receivableInvoices, receivablePayments, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, items);
    }

    /** Retains the original constructor for parts that report no sales or receivables documents. */
    public DemoCounts(int entities, int skus, int customers, int suppliers, int warehouses, int stores,
                     int movements, int purchaseOrders, int items) {
        this(entities, skus, customers, suppliers, warehouses, stores, movements, purchaseOrders,
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, items);
    }

    /** Counts for a part that creates nothing countable. */
    public static final DemoCounts NONE = new DemoCounts(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 0, 0);

    /** @return total records for progress reporting */
    public long total() {
        return (long) entities + skus + customers + suppliers + warehouses + stores + movements + purchaseOrders
                + salesOrders + receivableInvoices + receivablePayments + payableInvoices + payablePayments
                + subscriptions + subscriptionInvoices + subscriptionPayments + fixedAssets + salesReturns
                + fulfillmentReturns + customerReturnDispositions + receivableCredits + receivableRefunds
                + serviceTickets + productionOrders + items;
    }

    /** Counts the Manufacturing orders and their physical issue/output movements. */
    static DemoCounts forProductionHistory(int movements, int productionOrders, int items) {
        return new DemoCounts(0, 0, 0, 0, 0, 0, movements, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                0, productionOrders, items);
    }

    /** Creates the count for a part that only creates Service tickets. */
    static DemoCounts forServiceTickets(int serviceTickets) {
        return new DemoCounts(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                serviceTickets, 0);
    }
}
