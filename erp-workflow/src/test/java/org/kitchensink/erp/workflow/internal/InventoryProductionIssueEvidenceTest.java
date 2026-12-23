// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryWipDispositionEvent;
import org.kitchensink.erp.inventory.api.InventoryWipDispositionKind;
import org.kitchensink.erp.inventory.api.InventoryWipDispositionOutcome;
import org.kitchensink.erp.manufacturing.api.ProductionWipDispositionKind;
import org.kitchensink.erp.manufacturing.api.ProductionWipDispositionOutcome;
import org.kitchensink.erp.manufacturing.api.ProductionWipDispositionSnapshot;

/** Verifies that the Workflow evidence adapter preserves Inventory's exact WIP allocation identity and cost. */
class InventoryProductionIssueEvidenceTest {
    private static final long ENTITY_ID = 17;
    private static final long WORKFLOW_EVENT_ID = 7001;
    private static final long ISSUE_MOVEMENT_ID = 8501;
    private static final int ISSUE_LINE_NUMBER = 2;
    private static final String REQUEST_HASH = "ab".repeat(32);
    private static final Actor ACTOR = new Actor("wip-evidence-test", Actor.Role.ADMIN);

    @Test
    void mapsExactInventoryProductionAllocationToManufacturingSnapshot() {
        InventoryService inventory = mock(InventoryService.class);
        InventoryWipDispositionEvent event = new InventoryWipDispositionEvent(ENTITY_ID, ISSUE_MOVEMENT_ID,
                ISSUE_LINE_NUMBER, WORKFLOW_EVENT_ID, 3, InventoryWipDispositionKind.PRODUCTION,
                new BigDecimal("1.250000"), new BigDecimal("12.34"), new BigDecimal("2.000000"),
                new BigDecimal("20.00"), InventoryWipDispositionOutcome.ALLOCATED, null, REQUEST_HASH,
                "admin", Instant.parse("2026-03-17T10:15:30Z"));
        when(inventory.wipDispositionEvent(ACTOR, ENTITY_ID, WORKFLOW_EVENT_ID, ISSUE_MOVEMENT_ID,
                ISSUE_LINE_NUMBER)).thenReturn(event);
        InventoryProductionIssueEvidence evidence = new InventoryProductionIssueEvidence(inventory);

        ProductionWipDispositionSnapshot expected = new ProductionWipDispositionSnapshot(ENTITY_ID,
                ISSUE_MOVEMENT_ID, ISSUE_LINE_NUMBER, WORKFLOW_EVENT_ID, 3, ProductionWipDispositionKind.PRODUCTION,
                new BigDecimal("1.250000"), new BigDecimal("12.34"), ProductionWipDispositionOutcome.ALLOCATED,
                null, REQUEST_HASH);

        assertEquals(Optional.of(expected), evidence.wipDispositionEvent(ACTOR, ENTITY_ID, WORKFLOW_EVENT_ID,
                ISSUE_MOVEMENT_ID, ISSUE_LINE_NUMBER));
    }

    @Test
    void reportsMissingExactInventoryEventAsEmpty() {
        InventoryService inventory = mock(InventoryService.class);
        when(inventory.wipDispositionEvent(ACTOR, ENTITY_ID, WORKFLOW_EVENT_ID, ISSUE_MOVEMENT_ID,
                ISSUE_LINE_NUMBER)).thenThrow(new IllegalArgumentException("No matching event"));
        InventoryProductionIssueEvidence evidence = new InventoryProductionIssueEvidence(inventory);

        assertTrue(evidence.wipDispositionEvent(ACTOR, ENTITY_ID, WORKFLOW_EVENT_ID, ISSUE_MOVEMENT_ID,
                ISSUE_LINE_NUMBER).isEmpty());
    }
}