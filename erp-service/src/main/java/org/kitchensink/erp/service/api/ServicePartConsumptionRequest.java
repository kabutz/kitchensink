// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/** Idempotent request to issue actual Inventory parts against one Service ticket.
 *
 * @param requestKey canonical UUID used for Service idempotency
 * @param binId active Inventory source bin
 * @param consumedOn Inventory movement date
 * @param description movement explanation
 * @param lines exact SKU/quantity/unit and optional lot/serial selections
 */
public record ServicePartConsumptionRequest(String requestKey, long binId, LocalDate consumedOn,
                                            String description, List<ServicePartLineRequest> lines) {
    /** Normalizes the request key and defensively copies bounded part lines.
     *
     * @throws NullPointerException if a required value is {@code null}
     * @throws IllegalArgumentException if the UUID, bin, date, description or lines are invalid
     */
    public ServicePartConsumptionRequest {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(consumedOn, "consumedOn");
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(lines, "lines");
        requestKey = requestKey.strip().toLowerCase(Locale.ROOT);
        description = description.strip();
        if (!requestKey.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
                || !UUID.fromString(requestKey).toString().equals(requestKey) || binId < 1
                || description.isEmpty() || description.length() > 240 || lines.isEmpty() || lines.size() > 100
                || lines.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("Service parts request is invalid or outside its supported bounds.");
        }
        lines = List.copyOf(lines);
    }

}