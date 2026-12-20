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
 * @param items other records, for progress only
 */
public record DemoCounts(int entities, int skus, int customers, int suppliers, int warehouses, int stores,
                         int movements, int purchaseOrders, int items) {
    /** Counts for a part that creates nothing countable. */
    public static final DemoCounts NONE = new DemoCounts(0, 0, 0, 0, 0, 0, 0, 0, 0);

    /** @return total records for progress reporting */
    public long total() {
        return (long) entities + skus + customers + suppliers + warehouses + stores + movements + purchaseOrders
                + items;
    }
}
