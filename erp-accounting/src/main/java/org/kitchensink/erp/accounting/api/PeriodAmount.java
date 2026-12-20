// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Revenue assigned to an inclusive calendar bucket in the entity's functional currency.
 *
 * @param from inclusive first date, clipped to the requested range
 * @param to inclusive last date, clipped to the requested range
 * @param amount revenue credits less debits, in exact cents
 */
public record PeriodAmount(LocalDate from, LocalDate to, BigDecimal amount) {
    /** Rejects incomplete or reversed bucket values. */
    public PeriodAmount {
        if (from == null || to == null || amount == null || from.isAfter(to)) {
            throw new IllegalArgumentException("A period amount requires ordered dates and an amount.");
        }
    }
}