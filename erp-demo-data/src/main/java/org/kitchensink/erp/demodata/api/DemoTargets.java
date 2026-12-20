// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.api;

/**
 * Approximate target record counts over all three demo companies for one size (REQ-0002 sizes table).
 * Content packages read these targets; the loader reports the actual counts it created and never pads to reach them.
 * @param products SKUs
 * @param customers customer accounts
 * @param suppliers supplier accounts
 * @param employees employees
 * @param salesOrders sales orders
 * @param purchaseOrders purchase orders
 * @param productionOrders production orders
 * @param serviceTickets service tickets
 * @param projects projects
 * @param subscriptions subscriptions
 * @param fixedAssets fixed assets
 */
public record DemoTargets(int products, int customers, int suppliers, int employees, int salesOrders,
                          int purchaseOrders, int productionOrders, int serviceTickets, int projects,
                          int subscriptions, int fixedAssets) {

    /**
     * Splits a total over the three demo companies, giving the remainder to the first ones.
     * @param total target over all three companies
     * @param entityIndex zero-based company index, 0 to 2
     * @return that company's share
     */
    public static int share(int total, int entityIndex) {
        return total / 3 + (entityIndex < total % 3 ? 1 : 0);
    }
}
