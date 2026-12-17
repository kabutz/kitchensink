// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingAccount;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.fulfillment.api.FulfillmentStockEffect;
import org.kitchensink.erp.fulfillment.api.ShipmentConfirmation;
import org.kitchensink.erp.fulfillment.api.StockEffectType;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workflow.api.MovementCostPostingStatus;
import org.kitchensink.erp.workflow.api.MovementLineCostPosting;
import org.kitchensink.erp.workflow.api.ShipmentCostPostingRun;
import org.kitchensink.erp.workflow.api.ShipmentPostingWorkflowService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Transactional;

/** Coordinates shared-transaction shipment confirmation, source validation, and durable COGS evidence. */
public class JdbcShipmentPostingWorkflowService implements ShipmentPostingWorkflowService {
    private static final String SOURCE_TYPE = "SHIPMENT_COGS";
    private static final String JOURNAL_DESCRIPTION = "Shipment cost of goods sold";

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final FulfillmentService fulfillment;
    private final AccountingService accounting;

    /** Creates the JDBC-backed Workflow service.
     * @param jdbc shared transaction-aware JDBC access
     * @param platform entity ownership and currency contract
     * @param fulfillment physical shipment owner
     * @param accounting ledger owner
     */
    public JdbcShipmentPostingWorkflowService(JdbcTemplate jdbc, PlatformService platform,
                                               FulfillmentService fulfillment, AccountingService accounting) {
        this.jdbc = Objects.requireNonNull(jdbc);
        this.platform = Objects.requireNonNull(platform);
        this.fulfillment = Objects.requireNonNull(fulfillment);
        this.accounting = Objects.requireNonNull(accounting);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public ShipmentCostPostingRun confirmShipmentAndPostCogs(
            Actor actor, long entityId, long shipmentId, LocalDate shippedOn) {
        if (entityId < 1 || shipmentId < 1 || shippedOn == null) {
            throw new IllegalArgumentException("Entity, shipment, and physical shipment date are required.");
        }
        authorizeWrite(actor, entityId);
        LegalEntity entity = platform.legalEntity(actor, entityId);
        ShipmentCostPostingRun existing = findRunByShipment(entityId, shipmentId);
        if (existing != null) {
            return exactRetry(existing, shippedOn);
        }

        ShipmentConfirmation confirmation = fulfillment.confirmShipment(actor, entityId, shipmentId, shippedOn);
        if (confirmation == null) {
            throw new IllegalStateException("Fulfillment returned no shipment confirmation outcome.");
        }
        if (!confirmation.newlyConfirmed()) {
            existing = findRunByShipment(entityId, shipmentId);
            if (existing != null) {
                return exactRetry(existing, shippedOn);
            }
            throw new IllegalArgumentException("An already-confirmed shipment has no atomic Workflow run.");
        }

        Set<Long> movementIds = validatedMovementIds(confirmation);
        List<ValidatedEffect> effects = validateEffects(
                fulfillment.shipmentStockEffects(actor, entityId, shipmentId),
                movementIds, entityId, shipmentId, shippedOn, entity.currency());
        boolean hasValue = effects.stream().anyMatch(effect -> effect.cogsAmount().signum() > 0);
        AccountingAccount cogsAccount = null;
        AccountingAccount inventoryAccount = null;
        if (hasValue) {
            cogsAccount = requireAccount(actor, entityId, AccountRole.COGS, AccountType.EXPENSE);
            inventoryAccount = requireAccount(actor, entityId, AccountRole.INVENTORY, AccountType.ASSET);
        }

        List<MovementLineCostPosting> postings = new ArrayList<>();
        for (ValidatedEffect effect : effects) {
            FulfillmentStockEffect source = effect.source();
            if (effect.cogsAmount().signum() == 0) {
                postings.add(new MovementLineCostPosting(source.inventoryMovementId(),
                        source.inventoryMovementLineNumber(), MovementCostPostingStatus.NO_VALUE,
                        null, source.movementDate(), source.currency(), effect.cogsAmount()));
            } else {
                long journalId = accounting.postBalanced(actor, entityId,
                        journalReference(source.inventoryMovementId(), source.inventoryMovementLineNumber()),
                        SOURCE_TYPE, sourceReference(source.inventoryMovementId(),
                                source.inventoryMovementLineNumber()), shippedOn, JOURNAL_DESCRIPTION,
                        List.of(new JournalLineRequest(cogsAccount.id(), effect.cogsAmount(), BigDecimal.ZERO,
                                        null, "Shipment COGS"),
                                new JournalLineRequest(inventoryAccount.id(), BigDecimal.ZERO,
                                        effect.cogsAmount(), null, "Inventory issued")));
                postings.add(new MovementLineCostPosting(source.inventoryMovementId(),
                        source.inventoryMovementLineNumber(), MovementCostPostingStatus.POSTED,
                        journalId, source.movementDate(), source.currency(), effect.cogsAmount()));
            }
        }

        long runId = insertRun(actor, entityId, shipmentId, shippedOn);
        for (int index = 0; index < postings.size(); index++) {
            insertPosting(entityId, runId, index + 1, postings.get(index));
        }
        return new ShipmentCostPostingRun(runId, entityId, shipmentId, shippedOn, postings);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public ShipmentCostPostingRun shipmentCostPostingRun(Actor actor, long entityId, long runId) {
        if (entityId < 1 || runId < 1) {
            throw new IllegalArgumentException("Entity and Workflow run identifiers must be positive.");
        }
        platform.legalEntity(actor, entityId);
        return loadRun(entityId, runId);
    }

    private void authorizeWrite(Actor actor, long entityId) {
        if (actor == null) {
            throw new IllegalArgumentException("Actor is required.");
        }
        if (actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may confirm shipments and post COGS.");
        }
        platform.legalEntity(actor, entityId);
    }

    private AccountingAccount requireAccount(Actor actor, long entityId, AccountRole role, AccountType expectedType) {
        AccountingAccount account = accounting.requireMappedAccount(actor, entityId, role);
        if (account.type() != expectedType) {
            throw new IllegalStateException("Accounting returned an invalid mapped " + role + " account type.");
        }
        return account;
    }

    private Set<Long> validatedMovementIds(ShipmentConfirmation confirmation) {
        List<Long> ids = confirmation.inventoryMovementIds();
        if (ids.isEmpty() || ids.stream().anyMatch(id -> id == null || id < 1)) {
            throw new IllegalStateException("A new shipment confirmation must return positive Inventory movement IDs.");
        }
        Set<Long> unique = new HashSet<>(ids);
        if (unique.size() != ids.size()) {
            throw new IllegalStateException("Fulfillment returned duplicate Inventory movement IDs.");
        }
        return Set.copyOf(unique);
    }

    private List<ValidatedEffect> validateEffects(List<FulfillmentStockEffect> effects, Set<Long> movementIds,
                                                   long entityId, long shipmentId, LocalDate shippedOn,
                                                   String currency) {
        if (effects == null || effects.isEmpty()) {
            throw new IllegalStateException("A newly confirmed shipment has no physical stock effects.");
        }
        Set<SourceKey> sourceKeys = new HashSet<>();
        Set<Long> effectMovementIds = new HashSet<>();
        List<ValidatedEffect> validated = new ArrayList<>();
        for (FulfillmentStockEffect effect : effects) {
            if (effect == null || effect.entityId() != entityId || effect.shipmentId() != shipmentId
                    || effect.returnId() != null || effect.type() != StockEffectType.SHIPMENT_ISSUE
                    || effect.inventoryMovementId() < 1 || effect.inventoryMovementLineNumber() < 1
                    || !movementIds.contains(effect.inventoryMovementId())) {
                throw new IllegalStateException("Fulfillment returned a foreign or invalid shipment stock effect.");
            }
            if (effect.movementDate() == null || !shippedOn.equals(effect.movementDate())) {
                throw new IllegalStateException("Inventory movement date does not match the physical shipment date.");
            }
            if (effect.currency() == null || !effect.currency().equals(currency)) {
                throw new IllegalStateException("Inventory effect currency does not match the entity functional currency.");
            }
            if (effect.stockValueChange() == null || effect.stockValueChange().signum() > 0) {
                throw new IllegalStateException("A shipment issue must have a non-positive signed stock value change.");
            }
            SourceKey key = new SourceKey(effect.inventoryMovementId(), effect.inventoryMovementLineNumber());
            if (!sourceKeys.add(key)) {
                throw new IllegalStateException("Fulfillment returned a duplicate Inventory movement line.");
            }
            effectMovementIds.add(effect.inventoryMovementId());
            validated.add(new ValidatedEffect(effect, effect.stockValueChange().negate()));
        }
        if (!effectMovementIds.equals(movementIds)) {
            throw new IllegalStateException("Fulfillment stock effects do not match the confirmed movement identifiers.");
        }
        return List.copyOf(validated);
    }

    private ShipmentCostPostingRun findRunByShipment(long entityId, long shipmentId) {
        List<Long> runIds = jdbc.query("SELECT id FROM workflow_shipment_cost_posting_run "
                        + "WHERE entity_id = ? AND shipment_id = ?",
                (rs, row) -> rs.getLong("id"), entityId, shipmentId);
        if (runIds.size() > 1) {
            throw new IllegalStateException("Shipment has more than one Workflow posting run.");
        }
        return runIds.isEmpty() ? null : loadRun(entityId, runIds.getFirst());
    }

    private ShipmentCostPostingRun exactRetry(ShipmentCostPostingRun existing, LocalDate shippedOn) {
        if (!existing.shippedOn().equals(shippedOn)) {
            throw new IllegalArgumentException("The shipment already has a Workflow run for a different date.");
        }
        return existing;
    }

    private ShipmentCostPostingRun loadRun(long entityId, long runId) {
        WorkflowHeader header = jdbc.query("SELECT id, shipment_id, shipped_on "
                        + "FROM workflow_shipment_cost_posting_run WHERE entity_id = ? AND id = ?",
                (rs, row) -> new WorkflowHeader(rs.getLong("id"), rs.getLong("shipment_id"),
                        rs.getDate("shipped_on").toLocalDate()), entityId, runId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Workflow shipment posting run was not found."));
        List<MovementLineCostPosting> postings = jdbc.query("SELECT inventory_movement_id, movement_line_number, "
                        + "posting_status, journal_id, movement_date, currency, cogs_amount "
                        + "FROM workflow_shipment_cost_posting_line WHERE entity_id = ? AND run_id = ? "
                        + "ORDER BY sequence_number",
                (rs, row) -> new MovementLineCostPosting(rs.getLong("inventory_movement_id"),
                        rs.getInt("movement_line_number"), MovementCostPostingStatus.valueOf(
                        rs.getString("posting_status")), nullableLong(rs, "journal_id"),
                        rs.getDate("movement_date").toLocalDate(), rs.getString("currency"),
                        rs.getBigDecimal("cogs_amount")), entityId, runId);
        return new ShipmentCostPostingRun(header.runId(), entityId, header.shipmentId(), header.shippedOn(), postings);
    }

    private long insertRun(Actor actor, long entityId, long shipmentId, LocalDate shippedOn) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("INSERT INTO workflow_shipment_cost_posting_run "
                    + "(entity_id, shipment_id, shipped_on, created_by) VALUES (?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, entityId);
            statement.setLong(2, shipmentId);
            statement.setObject(3, shippedOn);
            statement.setString(4, actor.id());
            return statement;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("Database did not return a Workflow run identifier.");
        }
        return key.longValue();
    }

    private void insertPosting(long entityId, long runId, int sequence, MovementLineCostPosting posting) {
        int updated = jdbc.update("INSERT INTO workflow_shipment_cost_posting_line "
                        + "(entity_id, run_id, sequence_number, inventory_movement_id, movement_line_number, "
                        + "posting_status, journal_id, movement_date, currency, cogs_amount) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, runId, sequence, posting.inventoryMovementId(), posting.movementLineNumber(),
                posting.status().name(), posting.journalId(), posting.movementDate(), posting.currency(),
                posting.cogsAmount());
        if (updated != 1) {
            throw new IllegalStateException("Workflow did not persist a shipment movement posting.");
        }
    }

    private static Long nullableLong(java.sql.ResultSet resultSet, String column) throws java.sql.SQLException {
        long value = resultSet.getLong(column);
        return resultSet.wasNull() ? null : value;
    }

    private static String sourceReference(long movementId, int lineNumber) {
        return movementId + ":" + lineNumber;
    }

    static String journalReference(long movementId, int lineNumber) {
        if (movementId < 1 || lineNumber < 1) {
            throw new IllegalArgumentException("Movement and line identifiers must be positive.");
        }
        BigInteger value = BigInteger.valueOf(movementId).shiftLeft(Integer.SIZE - 1)
                .add(BigInteger.valueOf(lineNumber));
        return "S" + value.toString(36).toUpperCase(Locale.ROOT);
    }

    private record SourceKey(long movementId, int lineNumber) {}

    private record ValidatedEffect(FulfillmentStockEffect source, BigDecimal cogsAmount) {}

    private record WorkflowHeader(long runId, long shipmentId, LocalDate shippedOn) {}
}