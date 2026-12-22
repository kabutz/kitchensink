// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.PreparedStatement;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.DeliveredEvidenceCompleteness;
import org.kitchensink.erp.fulfillment.api.DeliveredShipmentEvidence;
import org.kitchensink.erp.fulfillment.api.DeliveredShipmentEvidencePage;
import org.kitchensink.erp.fulfillment.api.ExceptionResolution;
import org.kitchensink.erp.fulfillment.api.FulfillmentDeliveryEvidenceSnapshot;
import org.kitchensink.erp.fulfillment.api.FulfillmentHistory;
import org.kitchensink.erp.fulfillment.api.FulfillmentPage;
import org.kitchensink.erp.fulfillment.api.FulfillmentReceivedReturn;
import org.kitchensink.erp.fulfillment.api.FulfillmentReceivedReturnCohortPage;
import org.kitchensink.erp.fulfillment.api.FulfillmentReceivedReturnLine;
import org.kitchensink.erp.fulfillment.api.FulfillmentReceivedReturnSnapshot;
import org.kitchensink.erp.fulfillment.api.FulfillmentReturn;
import org.kitchensink.erp.fulfillment.api.FulfillmentReturnLine;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.fulfillment.api.FulfillmentStockEffect;
import org.kitchensink.erp.fulfillment.api.Parcel;
import org.kitchensink.erp.fulfillment.api.ParcelLine;
import org.kitchensink.erp.fulfillment.api.PickWave;
import org.kitchensink.erp.fulfillment.api.PickWaveLine;
import org.kitchensink.erp.fulfillment.api.PickWaveStatus;
import org.kitchensink.erp.fulfillment.api.ReturnCondition;
import org.kitchensink.erp.fulfillment.api.ReturnLineRequest;
import org.kitchensink.erp.fulfillment.api.Shipment;
import org.kitchensink.erp.fulfillment.api.ShipmentConfirmation;
import org.kitchensink.erp.fulfillment.api.ShipmentException;
import org.kitchensink.erp.fulfillment.api.ShipmentStatus;
import org.kitchensink.erp.fulfillment.api.ShippingRate;
import org.kitchensink.erp.fulfillment.api.StockEffectType;
import org.kitchensink.erp.fulfillment.api.TrackingEvent;
import org.kitchensink.erp.fulfillment.api.TrackingEventType;
import org.kitchensink.erp.inventory.api.InventoryMovement;
import org.kitchensink.erp.inventory.api.InventoryReservation;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.sales.api.SalesOrder;
import org.kitchensink.erp.sales.api.SalesOrderLine;
import org.kitchensink.erp.sales.api.SalesReservation;
import org.kitchensink.erp.sales.api.SalesReturnAuthorization;
import org.kitchensink.erp.sales.api.SalesReturnLine;
import org.kitchensink.erp.sales.api.SalesReturnStatus;
import org.kitchensink.erp.sales.api.SalesService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Persists Fulfillment snapshots and coordinates stock/order effects in the caller's transaction.
 * Carrier rates and tracking are local deterministic simulations; no network call is made.
 */
public class JdbcFulfillmentService implements FulfillmentService {
    private static final BigDecimal MAX_QUANTITY = new BigDecimal("9999999999999.999999");
    /** Existing DECIMAL(12,3) gross-weight storage bound in kilograms. */
    private static final BigDecimal MAX_WEIGHT_KG = new BigDecimal("999999999.999");
    /** Existing DECIMAL(12,2) outer-dimension storage bound in centimetres. */
    private static final BigDecimal MAX_DIMENSION_CM = new BigDecimal("9999999999.99");
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_EVIDENCE_PAGE = 1000;
    private static final int MAX_RETURN_COHORT_PAGE = 1000;
    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final InventoryService inventory;
    private final SalesService sales;
    private final Clock clock;

    /**
     * Creates the JDBC implementation.
     * @param jdbc transaction-aware database access
     * @param platform entity access and audit
     * @param inventory public stock and traceability operations
     * @param sales public order and return-authorization operations
     * @param clock deterministic local event clock
     */
    public JdbcFulfillmentService(JdbcTemplate jdbc, PlatformService platform, InventoryService inventory,
                                  SalesService sales, Clock clock) {
        this.jdbc = Objects.requireNonNull(jdbc);
        this.platform = Objects.requireNonNull(platform);
        this.inventory = Objects.requireNonNull(inventory);
        this.sales = Objects.requireNonNull(sales);
        this.clock = Objects.requireNonNull(clock);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public long createPickWave(Actor actor, long entityId, String reference, long salesOrderId,
                              List<Long> salesReservationIds) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String ref = reference(reference, "pick-wave reference");
        List<Long> reservationIds = normalizedIds(salesReservationIds);
        if (reservationIds.isEmpty() || reservationIds.size() > 25) {
            throw new IllegalArgumentException("A pick wave must contain between one and 25 reservations.");
        }
        SalesOrder order = sales.order(actor, entityId, salesOrderId);
        if (Set.of("DRAFT", "ON_HOLD", "CANCELLED", "FULFILLED").contains(order.status().name())) {
            throw new IllegalArgumentException("Only a submitted, fulfillable Sales order can be picked.");
        }
        String hash = sha256(salesOrderId + "|" + reservationIds);
        Long existingId = optionalId("SELECT id FROM fulfillment_pick_wave WHERE entity_id = ? AND reference = ?",
                entityId, ref);
        if (existingId != null) {
            String existingHash = jdbc.queryForObject("SELECT request_hash FROM fulfillment_pick_wave "
                    + "WHERE entity_id = ? AND id = ?", String.class, entityId, existingId);
            if (hash.equals(existingHash)) {
                return existingId;
            }
            throw new IllegalArgumentException("Pick-wave reference already belongs to another request.");
        }
        Map<Long, SalesReservation> reservations = sales.reservations(actor, entityId, salesOrderId).stream()
                .collect(Collectors.toMap(SalesReservation::id, Function.identity()));
        List<SalesOrderLine> orderLines = order.lines();
        long waveId = insertId("INSERT INTO fulfillment_pick_wave "
                        + "(entity_id, reference, request_hash, sales_order_id, sales_order_reference, status, created_by) "
                        + "VALUES (?, ?, ?, ?, ?, 'DRAFT', ?)",
                entityId, ref, hash, salesOrderId, order.reference(), actor.id());
        int lineNumber = 0;
        try {
            for (Long reservationId : reservationIds) {
                SalesReservation reservation = reservations.get(reservationId);
                if (reservation == null || !"ACTIVE".equals(reservation.status())) {
                    throw new IllegalArgumentException("Every selected Sales reservation must be active on this order.");
                }
                SalesOrderLine orderLine = orderLines.stream()
                        .filter(line -> line.lineNumber() == reservation.lineNumber())
                        .findFirst().orElseThrow(() -> new IllegalArgumentException("Reservation order line is missing."));
                InventoryReservation stockReservation = inventory.reservation(actor, entityId,
                        reservation.inventoryReservationId());
                if (!"ACTIVE".equals(stockReservation.status())
                        || stockReservation.skuId() != orderLine.skuId()
                        || stockReservation.quantity().compareTo(reservation.quantity()) != 0) {
                    throw new IllegalArgumentException("Sales and Inventory reservation snapshots do not agree.");
                }
                jdbc.update("INSERT INTO fulfillment_pick_wave_line "
                                + "(entity_id, wave_id, line_number, sales_reservation_id, inventory_reservation_id, "
                                + "sales_line_number, sku_code, description, unit_code, reserved_quantity) "
                                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                        entityId, waveId, ++lineNumber, reservation.id(), reservation.inventoryReservationId(),
                        orderLine.lineNumber(), orderLine.skuCode(), orderLine.description(),
                        orderLine.unitCode(), reservation.quantity());
            }
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("A Sales reservation can belong to only one pick wave.", ex);
        }
        history(actor, entityId, "PICK_WAVE", waveId, null, "DRAFT", "Wave created from active reservations.");
        audit(actor, "Fulfillment pick wave created: " + ref);
        return waveId;
    }

    /** {@inheritDoc} */
    @Override
    public PickWave pickWave(Actor actor, long entityId, long waveId) {
        authorizeRead(actor, entityId);
        WaveHeader header = waveHeader(entityId, waveId);
        List<PickWaveLine> lines = jdbc.query("SELECT line_number, sales_reservation_id, inventory_reservation_id, "
                        + "sales_line_number, sku_code, description, unit_code, reserved_quantity, picked_quantity "
                        + "FROM fulfillment_pick_wave_line WHERE entity_id = ? AND wave_id = ? ORDER BY line_number",
                (rs, row) -> new PickWaveLine(rs.getInt("line_number"), rs.getLong("sales_reservation_id"),
                        rs.getLong("inventory_reservation_id"), rs.getInt("sales_line_number"),
                        rs.getString("sku_code"), rs.getString("description"), rs.getString("unit_code"),
                        rs.getBigDecimal("reserved_quantity"), rs.getBigDecimal("picked_quantity")),
                entityId, waveId);
        return new PickWave(header.id(), header.entityId(), header.reference(), header.salesOrderId(),
                header.salesOrderReference(), PickWaveStatus.valueOf(header.status()), header.createdAt(), lines);
    }

    /** {@inheritDoc} */
    @Override
    public FulfillmentPage<PickWave> searchPickWaves(Actor actor, long entityId, String text,
                                                      PickWaveStatus status, int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text, page, size);
        String query = optional(text);
        String state = status == null ? null : status.name();
        long total = jdbc.queryForObject("SELECT COUNT(*) FROM fulfillment_pick_wave w WHERE w.entity_id = ? "
                        + "AND (? IS NULL OR w.status = ?) AND (? = '' OR LOCATE(LOWER(?), LOWER(w.reference)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(w.sales_order_reference)) > 0 "
                        + "OR EXISTS (SELECT 1 FROM fulfillment_pick_wave_line l WHERE l.entity_id = w.entity_id "
                        + "AND l.wave_id = w.id AND LOCATE(LOWER(?), LOWER(l.sku_code)) > 0))",
                Long.class, entityId, state, state, query, query, query, query);
        List<Long> ids = jdbc.queryForList("SELECT w.id FROM fulfillment_pick_wave w WHERE w.entity_id = ? "
                        + "AND (? IS NULL OR w.status = ?) AND (? = '' OR LOCATE(LOWER(?), LOWER(w.reference)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(w.sales_order_reference)) > 0 "
                        + "OR EXISTS (SELECT 1 FROM fulfillment_pick_wave_line l WHERE l.entity_id = w.entity_id "
                        + "AND l.wave_id = w.id AND LOCATE(LOWER(?), LOWER(l.sku_code)) > 0)) "
                        + "ORDER BY w.created_at DESC, w.id DESC LIMIT ? OFFSET ?",
                Long.class, entityId, state, state, query, query, query, query, size, page * size);
        return new FulfillmentPage<>(ids.stream().map(id -> pickWave(actor, entityId, id)).toList(),
                total, (page + 1L) * size < total);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public void releasePickWave(Actor actor, long entityId, long waveId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        WaveHeader wave = waveHeader(entityId, waveId);
        if ("OPEN".equals(wave.status())) {
            return;
        }
        requireStatus(wave.status(), "DRAFT", "Only a draft pick wave can be released.");
        jdbc.update("UPDATE fulfillment_pick_wave SET status = 'OPEN' WHERE entity_id = ? AND id = ?",
                entityId, waveId);
        history(actor, entityId, "PICK_WAVE", waveId, "DRAFT", "OPEN", "Wave released to warehouse picking.");
        audit(actor, "Fulfillment pick wave released: " + wave.reference());
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public void recordPick(Actor actor, long entityId, long waveId, int lineNumber, BigDecimal requestedQuantity) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        WaveHeader wave = waveHeader(entityId, waveId);
        WaveLineRow line = waveLine(entityId, waveId, lineNumber);
        BigDecimal quantity = positiveQuantity(requestedQuantity, "picked quantity");
        if (quantity.compareTo(line.reservedQuantity()) > 0) {
            throw new IllegalArgumentException("Picked quantity cannot exceed the active reservation.");
        }
        if (quantity.compareTo(line.reservedQuantity()) != 0) {
            throw new IllegalArgumentException("A short pick must be resolved by cancelling and re-reserving the line.");
        }
        if (line.pickedQuantity().compareTo(quantity) == 0) {
            return;
        }
        requireStatus(wave.status(), "OPEN", "Only an open pick wave accepts picks.");
        jdbc.update("UPDATE fulfillment_pick_wave_line SET picked_quantity = ?, picked_by = ?, picked_at = ? "
                        + "WHERE entity_id = ? AND wave_id = ? AND line_number = ? AND picked_quantity = 0",
                quantity, actor.id(), clock.instant(), entityId, waveId, lineNumber);
        boolean complete = jdbc.queryForObject("SELECT COUNT(*) FROM fulfillment_pick_wave_line "
                + "WHERE entity_id = ? AND wave_id = ? AND picked_quantity <> reserved_quantity",
                Integer.class, entityId, waveId) == 0;
        String next = complete ? "PICKED" : "OPEN";
        if (complete) {
            jdbc.update("UPDATE fulfillment_pick_wave SET status = 'PICKED' WHERE entity_id = ? AND id = ?",
                    entityId, waveId);
        }
        history(actor, entityId, "PICK_WAVE", waveId, "OPEN", next,
                "Picked " + quantity.toPlainString() + " " + line.unitCode() + " of " + line.skuCode() + ".");
        audit(actor, "Fulfillment pick recorded: " + wave.reference() + " line " + lineNumber);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public void cancelPickWave(Actor actor, long entityId, long waveId, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        WaveHeader wave = waveHeader(entityId, waveId);
        String note = required(reason, 240, "cancellation reason");
        if ("CANCELLED".equals(wave.status())) {
            return;
        }
        if (!Set.of("DRAFT", "OPEN").contains(wave.status())) {
            throw new IllegalArgumentException("Only an unpicked draft or open wave can be cancelled.");
        }
        if (jdbc.queryForObject("SELECT COUNT(*) FROM fulfillment_pick_wave_line "
                + "WHERE entity_id = ? AND wave_id = ? AND picked_quantity > 0",
                Integer.class, entityId, waveId) > 0) {
            throw new IllegalArgumentException("Picked goods must be reconciled before the wave can be cancelled.");
        }
        List<Long> reservationIds = jdbc.queryForList("SELECT sales_reservation_id "
                + "FROM fulfillment_pick_wave_line WHERE entity_id = ? AND wave_id = ?",
                Long.class, entityId, waveId);
        for (Long reservationId : reservationIds) {
            SalesReservation reservation = findSalesReservation(actor, entityId, wave.salesOrderId(), reservationId);
            if ("ACTIVE".equals(reservation.status())) {
                sales.releaseReservation(actor, entityId, reservationId, note);
            }
        }
        jdbc.update("UPDATE fulfillment_pick_wave SET status = 'CANCELLED' WHERE entity_id = ? AND id = ?",
                entityId, waveId);
        history(actor, entityId, "PICK_WAVE", waveId, wave.status(), "CANCELLED", note);
        audit(actor, "Fulfillment pick wave cancelled: " + wave.reference());
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public long createShipment(Actor actor, long entityId, String reference, long waveId, String recipient,
                               String address, String city, String postalCode, String countryCode) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        WaveHeader wave = waveHeader(entityId, waveId);
        requireStatus(wave.status(), "PICKED", "Only a fully picked wave can be packed.");
        String ref = reference(reference, "shipment reference");
        String to = required(recipient, 120, "recipient");
        String street = required(address, 180, "delivery address");
        String destinationCity = required(city, 80, "delivery city");
        String postal = required(postalCode, 24, "postal code");
        String country = required(countryCode, 2, "country code").toUpperCase(Locale.ROOT);
        if (!country.matches("[A-Z]{2}")) {
            throw new IllegalArgumentException("Country code must contain two ISO letters.");
        }
        String hash = sha256(waveId + "|" + to + "|" + street + "|" + destinationCity + "|" + postal + "|" + country);
        Long existingId = optionalId("SELECT id FROM fulfillment_shipment WHERE entity_id = ? AND reference = ?",
                entityId, ref);
        if (existingId != null) {
            String existingHash = jdbc.queryForObject("SELECT request_hash FROM fulfillment_shipment "
                    + "WHERE entity_id = ? AND id = ?", String.class, entityId, existingId);
            ShipmentHeader existing = shipmentHeader(entityId, existingId);
            // Legacy hashes use separators that are also valid destination text.
            if (hash.equals(existingHash) && existing.waveId() == waveId
                    && to.equals(existing.recipient()) && street.equals(existing.address())
                    && destinationCity.equals(existing.city()) && postal.equals(existing.postalCode())
                    && country.equals(existing.countryCode())) {
                return existingId;
            }
            throw new IllegalArgumentException("Shipment reference already belongs to another request.");
        }
        long shipmentId;
        try {
            shipmentId = insertId("INSERT INTO fulfillment_shipment "
                            + "(entity_id, reference, request_hash, wave_id, sales_order_id, sales_order_reference, "
                            + "recipient, address, city, postal_code, country_code, status, created_by) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PACKING', ?)",
                    entityId, ref, hash, waveId, wave.salesOrderId(), wave.salesOrderReference(), to,
                    street, destinationCity, postal, country, actor.id());
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("A shipment already exists for this pick wave.", ex);
        }
        List<PickWaveLine> lines = pickWave(actor, entityId, waveId).lines();
        for (PickWaveLine line : lines) {
            jdbc.update("INSERT INTO fulfillment_shipment_line "
                            + "(entity_id, shipment_id, wave_id, wave_line_number, sales_reservation_id, "
                            + "inventory_reservation_id, sales_line_number, sku_code, description, unit_code, quantity) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, shipmentId, waveId, line.lineNumber(), line.salesReservationId(),
                    line.inventoryReservationId(), line.salesLineNumber(), line.skuCode(),
                    line.description(), line.unitCode(), line.reservedQuantity());
        }
        history(actor, entityId, "SHIPMENT", shipmentId, null, "PACKING", "Shipment draft created from picked wave.");
        audit(actor, "Fulfillment shipment created: " + ref);
        return shipmentId;
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public long createParcel(Actor actor, long entityId, long shipmentId, String reference, String packaging,
                             BigDecimal weightKg, BigDecimal lengthCm, BigDecimal widthCm, BigDecimal heightCm) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        ShipmentHeader shipment = shipmentHeader(entityId, shipmentId);
        requireStatus(shipment.status(), "PACKING", "Parcels can only be changed before packing is frozen.");
        String ref = reference(reference, "parcel reference");
        String packageType = required(packaging, 60, "packaging type");
        BigDecimal weight = positiveDecimal(weightKg, "parcel weight", 3, MAX_WEIGHT_KG);
        BigDecimal length = positiveDecimal(lengthCm, "parcel length", 2, MAX_DIMENSION_CM);
        BigDecimal width = positiveDecimal(widthCm, "parcel width", 2, MAX_DIMENSION_CM);
        BigDecimal height = positiveDecimal(heightCm, "parcel height", 2, MAX_DIMENSION_CM);
        try {
            long id = insertId("INSERT INTO fulfillment_parcel "
                            + "(entity_id, shipment_id, reference, packaging, weight_kg, length_cm, width_cm, height_cm) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, shipmentId, ref, packageType, weight, length, width, height);
            audit(actor, "Fulfillment parcel created: " + ref);
            return id;
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Parcel reference already exists in this entity.", ex);
        }
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public void addParcelLine(Actor actor, long entityId, long shipmentId, long parcelId,
                              int waveLineNumber, BigDecimal requestedQuantity) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        ShipmentHeader shipment = shipmentHeader(entityId, shipmentId);
        requireStatus(shipment.status(), "PACKING", "Packed shipment contents are immutable.");
        BigDecimal quantity = positiveQuantity(requestedQuantity, "parcel line quantity");
        Long parcelOwner = optionalId("SELECT id FROM fulfillment_parcel "
                + "WHERE entity_id = ? AND shipment_id = ? AND id = ?", entityId, shipmentId, parcelId);
        if (parcelOwner == null) {
            throw new IllegalArgumentException("Parcel does not belong to this shipment.");
        }
        ShipmentLineRow line = shipmentLine(entityId, shipmentId, waveLineNumber);
        BigDecimal existingInParcel = jdbc.query("SELECT quantity FROM fulfillment_parcel_line "
                        + "WHERE entity_id = ? AND parcel_id = ? AND wave_line_number = ?",
                (rs, row) -> rs.getBigDecimal(1), entityId, parcelId, waveLineNumber)
                .stream().findFirst().orElse(null);
        if (existingInParcel != null) {
            if (existingInParcel.compareTo(quantity) == 0) {
                return;
            }
            throw new IllegalArgumentException("Parcel line already has a different quantity.");
        }
        BigDecimal assigned = jdbc.queryForObject("SELECT COALESCE(SUM(quantity), 0) "
                        + "FROM fulfillment_parcel_line WHERE entity_id = ? AND shipment_id = ? "
                        + "AND wave_line_number = ?",
                BigDecimal.class, entityId, shipmentId, waveLineNumber);
        if (assigned.add(quantity).compareTo(line.quantity()) > 0) {
            throw new IllegalArgumentException("Packed quantity cannot exceed the fully picked reservation.");
        }
        jdbc.update("INSERT INTO fulfillment_parcel_line "
                        + "(entity_id, shipment_id, parcel_id, wave_line_number, quantity) VALUES (?, ?, ?, ?, ?)",
                entityId, shipmentId, parcelId, waveLineNumber, quantity);
        audit(actor, "Fulfillment parcel contents updated: " + shipment.reference() + " line " + waveLineNumber);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public void removeParcelLine(Actor actor, long entityId, long shipmentId, long parcelId, int waveLineNumber) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        ShipmentHeader shipment = shipmentHeader(entityId, shipmentId);
        requireStatus(shipment.status(), "PACKING", "Packed shipment contents are immutable.");
        int removed = jdbc.update("DELETE FROM fulfillment_parcel_line WHERE entity_id = ? AND shipment_id = ? "
                        + "AND parcel_id = ? AND wave_line_number = ?",
                entityId, shipmentId, parcelId, waveLineNumber);
        if (removed == 0) {
            throw new IllegalArgumentException("Parcel line was not found.");
        }
        audit(actor, "Fulfillment parcel contents corrected: " + shipment.reference() + " line " + waveLineNumber);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public List<ShippingRate> simulateRates(Actor actor, long entityId, long shipmentId, String requestKey) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        ShipmentHeader shipment = shipmentHeader(entityId, shipmentId);
        requireStatus(shipment.status(), "PACKING", "Carrier rates can only be simulated before packing.");
        String key = reference(requestKey, "rate simulation key");
        List<Parcel> parcels = shipment(actor, entityId, shipmentId).parcels();
        if (parcels.isEmpty() || parcels.stream().anyMatch(parcel -> parcel.weightKg().signum() <= 0)) {
            throw new IllegalArgumentException("Create at least one parcel with a positive weight before rating.");
        }
        BigDecimal weight = parcels.stream().map(Parcel::weightKg).reduce(BigDecimal.ZERO, BigDecimal::add);
        String hash = sha256(shipmentId + "|" + weight.stripTrailingZeros().toPlainString());
        List<ShippingRate> prior = ratesByKey(actor, entityId, shipmentId, key);
        if (!prior.isEmpty()) {
            String priorHash = jdbc.queryForObject("SELECT request_hash FROM fulfillment_rate_quote "
                    + "WHERE entity_id = ? AND shipment_id = ? AND request_key = ? FETCH FIRST ROW ONLY",
                    String.class, entityId, shipmentId, key);
            if (!hash.equals(priorHash)) {
                throw new IllegalArgumentException("Rate simulation key already belongs to another package weight.");
            }
            return prior;
        }
        LegalEntity entity = platform.legalEntity(actor, entityId);
        int batch = jdbc.queryForObject("SELECT COALESCE(MAX(quote_batch), 0) + 1 "
                + "FROM fulfillment_rate_quote WHERE entity_id = ? AND shipment_id = ?",
                Integer.class, entityId, shipmentId);
        List<RateFormula> choices = List.of(
                new RateFormula("ParcelCo", "Saver", new BigDecimal("2.50"), new BigDecimal("0.95")),
                new RateFormula("ParcelCo", "Express", new BigDecimal("8.00"), new BigDecimal("1.50")),
                new RateFormula("LocalCourier", "Ground", new BigDecimal("4.25"), new BigDecimal("0.80")));
        for (RateFormula choice : choices) {
            BigDecimal amount = choice.base().add(weight.multiply(choice.perKg())).setScale(2, RoundingMode.HALF_UP);
            String formula = choice.base().toPlainString() + " + " + weight.toPlainString() + " kg x "
                    + choice.perKg().toPlainString() + " (rounded to currency minor unit)";
            jdbc.update("INSERT INTO fulfillment_rate_quote "
                            + "(entity_id, shipment_id, request_key, request_hash, quote_batch, carrier, service, "
                            + "currency, amount, formula) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, shipmentId, key, hash, batch, choice.carrier(), choice.service(),
                    entity.currency(), amount, formula);
        }
        audit(actor, "Local carrier rates simulated for shipment " + shipment.reference());
        return ratesByKey(actor, entityId, shipmentId, key);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public void selectRate(Actor actor, long entityId, long shipmentId, long rateId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        ShipmentHeader shipment = shipmentHeader(entityId, shipmentId);
        requireStatus(shipment.status(), "PACKING", "Carrier rate cannot change after packing.");
        ShippingRate rate = rate(actor, entityId, shipmentId, rateId);
        jdbc.update("UPDATE fulfillment_shipment SET selected_rate_id = ?, carrier = ?, service = ?, currency = ? "
                        + "WHERE entity_id = ? AND id = ?",
                rateId, rate.carrier(), rate.service(), rate.currency(), entityId, shipmentId);
        audit(actor, "Carrier rate selected for shipment " + shipment.reference() + ": "
                + rate.carrier() + " " + rate.service());
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public void markPacked(Actor actor, long entityId, long shipmentId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        ShipmentHeader shipment = shipmentHeader(entityId, shipmentId);
        if ("PACKED".equals(shipment.status())) {
            return;
        }
        requireStatus(shipment.status(), "PACKING", "Only a packing shipment can be frozen.");
        if (shipment.selectedRateId() == null) {
            throw new IllegalArgumentException("Select a simulated carrier rate before completing the packing slip.");
        }
        int parcelCount = jdbc.queryForObject("SELECT COUNT(*) FROM fulfillment_parcel "
                + "WHERE entity_id = ? AND shipment_id = ?", Integer.class, entityId, shipmentId);
        if (parcelCount == 0) {
            throw new IllegalArgumentException("Create at least one parcel before completing the packing slip.");
        }
        int incompleteLines = jdbc.queryForObject("SELECT COUNT(*) FROM fulfillment_shipment_line l "
                        + "WHERE l.entity_id = ? AND l.shipment_id = ? AND l.quantity <> COALESCE("
                        + "(SELECT SUM(p.quantity) FROM fulfillment_parcel_line p WHERE p.entity_id = l.entity_id "
                        + "AND p.shipment_id = l.shipment_id AND p.wave_line_number = l.wave_line_number), 0)",
                Integer.class, entityId, shipmentId);
        if (incompleteLines > 0) {
            throw new IllegalArgumentException("Every picked unit must be assigned to exactly one parcel.");
        }
        jdbc.update("UPDATE fulfillment_shipment SET status = 'PACKED' WHERE entity_id = ? AND id = ?",
                entityId, shipmentId);
        history(actor, entityId, "SHIPMENT", shipmentId, "PACKING", "PACKED",
                "Packing slip frozen; no stock has been issued.");
        audit(actor, "Fulfillment shipment packed: " + shipment.reference());
    }

    /** {@inheritDoc} */
    @Override
    public Shipment packingSlip(Actor actor, long entityId, long shipmentId) {
        Shipment result = shipment(actor, entityId, shipmentId);
        if ("PACKING".equals(result.status())) {
            throw new IllegalArgumentException("Packing slip is available after the shipment is packed.");
        }
        return result;
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public void confirmShipment(Actor actor, long entityId, long shipmentId) {
        confirmShipment(actor, entityId, shipmentId, null, false);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public ShipmentConfirmation confirmShipment(Actor actor, long entityId, long shipmentId, LocalDate shippedOn) {
        return confirmShipment(actor, entityId, shipmentId, shippedOn, true);
    }

    private ShipmentConfirmation confirmShipment(Actor actor, long entityId, long shipmentId,
                                                  LocalDate shippedOn, boolean dateAware) {
        authorizeWrite(actor, entityId);
        if (dateAware && shippedOn == null) {
            throw new IllegalArgumentException("Shipment date is required.");
        }
        lockEntity(entityId);
        ShipmentHeader shipment = shipmentHeader(entityId, shipmentId);
        if (Set.of("CONFIRMED", "IN_TRANSIT", "EXCEPTION", "DELIVERED").contains(shipment.status())) {
            if (!dateAware) {
                return new ShipmentConfirmation(false, List.of());
            }
            return confirmedShipmentRetry(actor, entityId, shipment, shippedOn);
        }
        requireStatus(shipment.status(), "PACKED", "Only a fully packed shipment can be confirmed.");
        List<ShipmentLineRow> lines = shipmentLines(entityId, shipmentId);
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("Shipment has no reserved order lines.");
        }
        List<Long> movementIds = new ArrayList<>();
        for (ShipmentLineRow line : lines) {
            SalesReservation reservation = findSalesReservation(actor, entityId,
                    shipment.salesOrderId(), line.salesReservationId());
            if (!"ACTIVE".equals(reservation.status())) {
                throw new IllegalArgumentException("Shipment line no longer has an active Sales reservation.");
            }
            InventoryMovement movement = fulfillShipmentLine(actor, entityId, shipment, line, reservation,
                    shippedOn, dateAware);
            for (var movementLine : movement.lines()) {
                jdbc.update("INSERT INTO fulfillment_shipment_issue_allocation "
                                + "(entity_id, shipment_id, wave_line_number, inventory_movement_id, "
                                + "movement_line_number, batch_code, serial_code, quantity) "
                                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                        entityId, shipmentId, line.waveLineNumber(), movement.id(), movementLine.lineNumber(),
                        movementLine.batchCode(), movementLine.serialCode(), movementLine.quantity());
            }
            jdbc.update("UPDATE fulfillment_shipment_line SET inventory_movement_id = ? "
                            + "WHERE entity_id = ? AND shipment_id = ? AND wave_line_number = ?",
                    movement.id(), entityId, shipmentId, line.waveLineNumber());
            movementIds.add(movement.id());
        }
        jdbc.update("UPDATE fulfillment_shipment SET status = 'CONFIRMED', confirmed_at = ? "
                        + "WHERE entity_id = ? AND id = ?",
                clock.instant(), entityId, shipmentId);
        history(actor, entityId, "SHIPMENT", shipmentId, "PACKED", "CONFIRMED",
                "Inventory was issued and Sales quantities reconciled atomically.");
        audit(actor, "Fulfillment shipment confirmed: " + shipment.reference());
        return new ShipmentConfirmation(true, movementIds);
    }

    private ShipmentConfirmation confirmedShipmentRetry(Actor actor, long entityId, ShipmentHeader shipment,
                                                         LocalDate shippedOn) {
        List<ShipmentLineRow> lines = shipmentLines(entityId, shipment.id());
        if (lines.isEmpty()) {
            throw new IllegalStateException("Confirmed shipment has no reserved order lines.");
        }
        List<Long> movementIds = new ArrayList<>();
        for (ShipmentLineRow line : lines) {
            SalesReservation reservation = findSalesReservation(actor, entityId,
                    shipment.salesOrderId(), line.salesReservationId());
            if (!"FULFILLED".equals(reservation.status()) || reservation.inventoryMovementId() == null
                    || line.movementId() == null) {
                throw new IllegalStateException("Confirmed shipment line has no fulfilled Inventory movement.");
            }
            InventoryMovement movement = fulfillShipmentLine(actor, entityId, shipment, line, reservation,
                    shippedOn, true);
            if (movement.id() != line.movementId() || movement.id() != reservation.inventoryMovementId()) {
                throw new IllegalStateException("Confirmed shipment does not match its Sales and Inventory movements.");
            }
            movementIds.add(movement.id());
        }
        return new ShipmentConfirmation(false, movementIds);
    }

    private InventoryMovement fulfillShipmentLine(Actor actor, long entityId, ShipmentHeader shipment,
                                                  ShipmentLineRow line, SalesReservation reservation,
                                                  LocalDate shippedOn, boolean dateAware) {
        String fulfillmentKey = "FUL-" + shipment.reference() + "-" + line.waveLineNumber();
        long movementId = dateAware
                ? sales.fulfillReservation(actor, entityId, reservation.id(), fulfillmentKey, shippedOn)
                : sales.fulfillReservation(actor, entityId, reservation.id(), fulfillmentKey);
        InventoryMovement movement = inventory.movement(actor, entityId, movementId);
        if (dateAware && !shippedOn.equals(movement.movementDate())) {
            throw new IllegalStateException("Inventory movement date does not match the physical shipment date.");
        }
        BigDecimal issued = movement.lines().stream().map(row -> row.quantity())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (issued.compareTo(line.quantity()) != 0) {
            throw new IllegalStateException("Inventory issue quantity does not match the packed reservation.");
        }
        return movement;
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public void dispatchShipment(Actor actor, long entityId, long shipmentId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        ShipmentHeader shipment = shipmentHeader(entityId, shipmentId);
        if ("IN_TRANSIT".equals(shipment.status())) {
            return;
        }
        requireStatus(shipment.status(), "CONFIRMED", "Only a stock-confirmed shipment can be dispatched.");
        String tracking = "KS" + sha256(entityId + "|" + shipment.reference()).substring(0, 18).toUpperCase(Locale.ROOT);
        jdbc.update("UPDATE fulfillment_shipment SET status = 'IN_TRANSIT', tracking_number = ?, dispatched_at = ? "
                        + "WHERE entity_id = ? AND id = ?",
                tracking, clock.instant(), entityId, shipmentId);
        history(actor, entityId, "SHIPMENT", shipmentId, "CONFIRMED", "IN_TRANSIT",
                "Shipment handed to locally simulated " + shipment.carrier() + " " + shipment.service() + ".");
        audit(actor, "Fulfillment shipment dispatched: " + shipment.reference());
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public long recordTrackingEvent(Actor actor, long entityId, long shipmentId, String carrierEventId,
                                   TrackingEventType type, Instant occurredAt, String detail,
                                   String recipientName, String proofReference) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        ShipmentHeader shipment = shipmentHeader(entityId, shipmentId);
        String eventKey = reference(carrierEventId, "carrier event id");
        if (type == null || occurredAt == null) {
            throw new IllegalArgumentException("Tracking event type and time are required.");
        }
        TrackingEventType eventType = type;
        Instant eventTime = occurredAt;
        String note = required(detail, 240, "tracking detail");
        String deliveredTo = optionalBounded(recipientName, 120, "delivery recipient");
        String proof = optionalBounded(proofReference, 120, "proof reference");
        if (eventType == TrackingEventType.DELIVERED && (deliveredTo.isEmpty() || proof.isEmpty())) {
            throw new IllegalArgumentException("Delivery requires a named recipient and proof reference.");
        }
        String hash = sha256(shipmentId + "|" + eventType + "|" + eventTime + "|" + note
                + "|" + deliveredTo + "|" + proof);
        Long existingId = optionalId("SELECT id FROM fulfillment_tracking_event "
                + "WHERE entity_id = ? AND carrier_event_id = ?", entityId, eventKey);
        if (existingId != null) {
            boolean matches = Boolean.TRUE.equals(jdbc.queryForObject(
                    "SELECT payload_hash = ? AND shipment_id = ? AND event_type = ? "
                            + "AND detail = ? AND COALESCE(recipient_name, '') = ? "
                            + "AND COALESCE(proof_reference, '') = ? FROM fulfillment_tracking_event "
                            + "WHERE entity_id = ? AND id = ?", Boolean.class,
                    hash, shipmentId, eventType.name(), note, deliveredTo, proof, entityId, existingId));
            // Keep the hash for exact event-time compatibility, and compare text field boundaries.
            if (matches) {
                return existingId;
            }
            throw new IllegalArgumentException("Carrier event id was already used for a different payload.");
        }
        requireStatus(shipment.status(), "IN_TRANSIT", "Tracking milestones require an in-transit shipment.");
        if (eventType == TrackingEventType.DELIVERED) {
            jdbc.update("INSERT INTO fulfillment_delivery_proof "
                            + "(entity_id, shipment_id, recipient_name, proof_reference, delivered_at, detail) "
                            + "VALUES (?, ?, ?, ?, ?, ?)",
                    entityId, shipmentId, deliveredTo, proof, eventTime, note);
            jdbc.update("UPDATE fulfillment_shipment SET status = 'DELIVERED' WHERE entity_id = ? AND id = ?",
                    entityId, shipmentId);
            history(actor, entityId, "SHIPMENT", shipmentId, "IN_TRANSIT", "DELIVERED",
                    "Proof of delivery recorded for " + deliveredTo + ".");
        } else if (eventType == TrackingEventType.FAILED || eventType == TrackingEventType.EXCEPTION) {
            jdbc.update("UPDATE fulfillment_shipment SET status = 'EXCEPTION' WHERE entity_id = ? AND id = ?",
                    entityId, shipmentId);
            insertException(actor, entityId, shipmentId, eventType.name(), note);
            history(actor, entityId, "SHIPMENT", shipmentId, "IN_TRANSIT", "EXCEPTION", note);
        }
        long id = insertId("INSERT INTO fulfillment_tracking_event "
                        + "(entity_id, shipment_id, carrier_event_id, payload_hash, event_type, occurred_at, detail, "
                        + "recipient_name, proof_reference) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, shipmentId, eventKey, hash, eventType.name(), eventTime, note,
                deliveredTo.isEmpty() ? null : deliveredTo, proof.isEmpty() ? null : proof);
        audit(actor, "Fulfillment tracking event " + eventType + " recorded for " + shipment.reference());
        return id;
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public long openException(Actor actor, long entityId, long shipmentId, String type, String detail) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        ShipmentHeader shipment = shipmentHeader(entityId, shipmentId);
        if (!Set.of("CONFIRMED", "IN_TRANSIT").contains(shipment.status())) {
            throw new IllegalArgumentException("Exceptions can only be opened for a confirmed shipment.");
        }
        String category = code(type, 40, "exception type");
        String note = required(detail, 240, "exception details");
        long id = insertException(actor, entityId, shipmentId, category, note);
        jdbc.update("UPDATE fulfillment_shipment SET status = 'EXCEPTION' WHERE entity_id = ? AND id = ?",
                entityId, shipmentId);
        history(actor, entityId, "SHIPMENT", shipmentId, shipment.status(), "EXCEPTION", note);
        audit(actor, "Fulfillment shipment exception opened: " + shipment.reference() + " " + category);
        return id;
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public void resolveException(Actor actor, long entityId, long exceptionId,
                                 ExceptionResolution resolution, String notes) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        ExceptionRow exception = exceptionRow(entityId, exceptionId);
        if (resolution == null) {
            throw new IllegalArgumentException("Shipment exception resolution is required.");
        }
        String note = required(notes, 240, "resolution notes");
        if ("RESOLVED".equals(exception.status())) {
            if (exception.resolution().equals(resolution.name()) && note.equals(exception.resolutionNotes())) {
                return;
            }
            throw new IllegalArgumentException("Shipment exception has already been resolved.");
        }
        ShipmentHeader shipment = shipmentHeader(entityId, exception.shipmentId());
        requireStatus(shipment.status(), "EXCEPTION", "Shipment is no longer waiting for exception resolution.");
        jdbc.update("UPDATE fulfillment_shipment_exception SET status = 'RESOLVED', resolution = ?, "
                        + "resolution_notes = ?, resolved_at = ? WHERE entity_id = ? AND id = ?",
                resolution.name(), note, clock.instant(), entityId, exceptionId);
        jdbc.update("UPDATE fulfillment_shipment SET status = 'IN_TRANSIT' WHERE entity_id = ? AND id = ?",
                entityId, shipment.id());
        history(actor, entityId, "SHIPMENT", shipment.id(), "EXCEPTION", "IN_TRANSIT", note);
        audit(actor, "Fulfillment shipment exception resolved: " + shipment.reference());
    }

    /** {@inheritDoc} */
    @Override
    public FulfillmentPage<ShipmentException> searchExceptions(Actor actor, long entityId,
                                                                boolean openOnly, int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch("", page, size);
        String status = openOnly ? "OPEN" : null;
        long total = jdbc.queryForObject("SELECT COUNT(*) FROM fulfillment_shipment_exception "
                + "WHERE entity_id = ? AND (? IS NULL OR status = ?)",
                Long.class, entityId, status, status);
        List<ShipmentException> rows = jdbc.query("SELECT id, exception_type, detail, status, resolution, "
                        + "opened_at, resolved_at FROM fulfillment_shipment_exception "
                        + "WHERE entity_id = ? AND (? IS NULL OR status = ?) "
                        + "ORDER BY opened_at DESC, id DESC LIMIT ? OFFSET ?",
                (rs, row) -> new ShipmentException(rs.getLong("id"), rs.getString("exception_type"),
                        rs.getString("detail"), rs.getString("status"), rs.getString("resolution"),
                        instant(rs, "opened_at"), instant(rs, "resolved_at")),
                entityId, status, status, size, page * size);
        return new FulfillmentPage<>(rows, total, (page + 1L) * size < total);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public long receiveReturn(Actor actor, long entityId, String reference, long salesReturnId,
                              List<ReturnLineRequest> requestedLines) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String ref = reference(reference, "return-receipt reference");
        SalesReturnAuthorization authorization = sales.returnAuthorization(actor, entityId, salesReturnId);
        if (authorization.status() != SalesReturnStatus.APPROVED) {
            throw new IllegalArgumentException("Only an approved Sales return can be physically received.");
        }
        if (requestedLines == null) {
            throw new IllegalArgumentException("Return receipt lines are required.");
        }
        TreeMap<Integer, BigDecimal> quantities = new TreeMap<>();
        for (ReturnLineRequest request : new ArrayList<>(requestedLines)) {
            if (request == null || request.salesLineNumber() <= 0) {
                throw new IllegalArgumentException("Return lines must identify an authorized Sales line.");
            }
            BigDecimal quantity = positiveQuantity(request.quantity(), "received return quantity");
            if (quantities.putIfAbsent(request.salesLineNumber(), quantity) != null) {
                throw new IllegalArgumentException("A Sales line may appear only once in a return receipt.");
            }
        }
        if (quantities.isEmpty() || quantities.size() > 25) {
            throw new IllegalArgumentException("A receipt must contain between one and 25 return lines.");
        }
        String payload = salesReturnId + "|" + quantities.entrySet().stream()
                .map(entry -> entry.getKey() + ":" + entry.getValue().stripTrailingZeros().toPlainString())
                .collect(Collectors.joining("|"));
        String hash = sha256(payload);
        Long existingId = optionalId("SELECT id FROM fulfillment_return_receipt "
                + "WHERE entity_id = ? AND reference = ?", entityId, ref);
        if (existingId != null) {
            String existingHash = jdbc.queryForObject("SELECT request_hash FROM fulfillment_return_receipt "
                    + "WHERE entity_id = ? AND id = ?", String.class, entityId, existingId);
            if (hash.equals(existingHash)) {
                return existingId;
            }
            throw new IllegalArgumentException("Return receipt reference belongs to a different payload.");
        }
        Map<Integer, SalesReturnLine> authorizedLines = authorization.lines().stream()
                .collect(Collectors.toMap(SalesReturnLine::lineNumber, Function.identity()));
        for (Map.Entry<Integer, BigDecimal> entry : quantities.entrySet()) {
            SalesReturnLine authorized = authorizedLines.get(entry.getKey());
            if (authorized == null) {
                throw new IllegalArgumentException("Return receipt line is not on the approved Sales authorization.");
            }
            BigDecimal alreadyReceived = jdbc.queryForObject("SELECT COALESCE(SUM(rl.quantity), 0) "
                            + "FROM fulfillment_return_receipt rh JOIN fulfillment_return_line rl "
                            + "ON rl.entity_id = rh.entity_id AND rl.return_id = rh.id "
                            + "WHERE rh.entity_id = ? AND rh.sales_return_id = ? AND rl.sales_line_number = ?",
                    BigDecimal.class, entityId, salesReturnId, entry.getKey());
            if (alreadyReceived.add(entry.getValue()).compareTo(authorized.authorizedQuantity()) > 0) {
                throw new IllegalArgumentException("Received quantity exceeds the approved return allowance.");
            }
            BigDecimal issuedAvailable = issuedAvailable(entityId, authorization.orderId(), entry.getKey());
            if (issuedAvailable.compareTo(entry.getValue()) < 0) {
                throw new IllegalArgumentException("Return quantity has no matching unreturned shipment trace.");
            }
        }
        long receiptId = insertId("INSERT INTO fulfillment_return_receipt "
                        + "(entity_id, reference, request_hash, sales_return_id, sales_return_reference, "
                        + "sales_order_id, status, reason, created_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?, 'QUARANTINED', ?, ?)",
                entityId, ref, hash, salesReturnId, authorization.reference(), authorization.orderId(),
                authorization.reason(), actor.id());
        SalesOrder order = sales.order(actor, entityId, authorization.orderId());
        int lineNumber = 0;
        for (Map.Entry<Integer, BigDecimal> entry : quantities.entrySet()) {
            SalesOrderLine orderLine = order.lines().stream()
                    .filter(line -> line.lineNumber() == entry.getKey()).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Approved Sales order line no longer exists."));
            jdbc.update("INSERT INTO fulfillment_return_line "
                            + "(entity_id, return_id, line_number, sales_line_number, sku_code, description, "
                            + "unit_code, quantity, inspection_condition) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'PENDING')",
                    entityId, receiptId, ++lineNumber, orderLine.lineNumber(), orderLine.skuCode(),
                    orderLine.description(), orderLine.unitCode(), entry.getValue());
        }
        history(actor, entityId, "RETURN", receiptId, null, "QUARANTINED",
                "Physical quantities received into Fulfillment quarantine; no stock is available.");
        audit(actor, "Fulfillment return received into quarantine: " + ref);
        return receiptId;
    }

    /** {@inheritDoc} */
    @Override
    public FulfillmentReturn returnDocument(Actor actor, long entityId, long returnId) {
        authorizeRead(actor, entityId);
        ReturnHeader header = returnHeader(entityId, returnId);
        List<FulfillmentReturnLine> lines = jdbc.query("SELECT line_number, sales_line_number, sku_code, "
                        + "description, quantity, inspection_condition, inspection_notes "
                        + "FROM fulfillment_return_line WHERE entity_id = ? AND return_id = ? ORDER BY line_number",
                (rs, row) -> new FulfillmentReturnLine(rs.getInt("line_number"),
                        rs.getInt("sales_line_number"), rs.getString("sku_code"), rs.getString("description"),
                        rs.getBigDecimal("quantity"), ReturnCondition.valueOf(rs.getString("inspection_condition")),
                        rs.getString("inspection_notes")), entityId, returnId);
        return new FulfillmentReturn(header.id(), header.entityId(), header.reference(), header.salesReturnId(),
                header.salesReturnReference(), header.status(), header.reason(), header.receivedAt(),
                lines, historyFor(actor, entityId, "RETURN", returnId));
    }

    /** {@inheritDoc} */
    @Override
    public FulfillmentPage<FulfillmentReturn> searchReturns(Actor actor, long entityId, String text,
                                                             String status, int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text, page, size);
        String query = optional(text);
        String state = status == null || status.isBlank() ? null : code(status, 12, "return status");
        if (state != null && !Set.of("QUARANTINED", "INSPECTED", "POSTED").contains(state)) {
            throw new IllegalArgumentException("Unknown Fulfillment return status.");
        }
        long total = jdbc.queryForObject("SELECT COUNT(*) FROM fulfillment_return_receipt r "
                        + "WHERE r.entity_id = ? AND (? IS NULL OR r.status = ?) "
                        + "AND (? = '' OR LOCATE(LOWER(?), LOWER(r.reference)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(r.sales_return_reference)) > 0 "
                        + "OR EXISTS (SELECT 1 FROM fulfillment_return_line l WHERE l.entity_id = r.entity_id "
                        + "AND l.return_id = r.id AND LOCATE(LOWER(?), LOWER(l.sku_code)) > 0))",
                Long.class, entityId, state, state, query, query, query, query);
        List<Long> ids = jdbc.queryForList("SELECT r.id FROM fulfillment_return_receipt r "
                        + "WHERE r.entity_id = ? AND (? IS NULL OR r.status = ?) "
                        + "AND (? = '' OR LOCATE(LOWER(?), LOWER(r.reference)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(r.sales_return_reference)) > 0 "
                        + "OR EXISTS (SELECT 1 FROM fulfillment_return_line l WHERE l.entity_id = r.entity_id "
                        + "AND l.return_id = r.id AND LOCATE(LOWER(?), LOWER(l.sku_code)) > 0)) "
                        + "ORDER BY r.received_at DESC, r.id DESC LIMIT ? OFFSET ?",
                Long.class, entityId, state, state, query, query, query, query, size, page * size);
        return new FulfillmentPage<>(ids.stream().map(id -> returnDocument(actor, entityId, id)).toList(),
                total, (page + 1L) * size < total);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public FulfillmentReceivedReturnSnapshot openReceivedReturnCohortSnapshot(Actor actor, long entityId,
                                                                               Instant startsAtInclusive,
                                                                               Instant endsAtExclusive,
                                                                               Instant asOf) {
        authorizeRead(actor, entityId);
        validateReceivedReturnBounds(startsAtInclusive, endsAtExclusive, asOf);
        lockEntity(entityId);
        long returnHighWatermark = jdbc.queryForObject("SELECT COALESCE(MAX(id), 0) "
                + "FROM fulfillment_return_receipt WHERE entity_id = ?", Long.class, entityId);
        long historyHighWatermark = jdbc.queryForObject("SELECT COALESCE(MAX(id), 0) "
                + "FROM fulfillment_document_history WHERE entity_id = ? AND document_type = 'RETURN'",
                Long.class, entityId);
        String token = receivedReturnSnapshotToken(entityId, startsAtInclusive, endsAtExclusive, asOf,
                returnHighWatermark, historyHighWatermark);
        return new FulfillmentReceivedReturnSnapshot(entityId, startsAtInclusive, endsAtExclusive, asOf,
                returnHighWatermark, historyHighWatermark, token);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public FulfillmentReceivedReturnCohortPage searchReceivedReturnCohort(Actor actor, long entityId,
                                                                           String snapshotToken,
                                                                           int page, int size) {
        authorizeRead(actor, entityId);
        validateReceivedReturnPage(page, size);
        ReceivedReturnSnapshotClaim snapshot = receivedReturnSnapshotClaim(snapshotToken, entityId);
        OffsetDateTime startsAt = receivedReturnDateTime(snapshot.startsAtInclusive());
        OffsetDateTime endsAt = receivedReturnDateTime(snapshot.endsAtExclusive());
        OffsetDateTime asOf = receivedReturnDateTime(snapshot.asOf());
        long total = jdbc.queryForObject("SELECT COUNT(*) FROM fulfillment_return_receipt r "
                        + "WHERE r.entity_id = ? AND r.id <= ? AND r.received_at >= ? "
                        + "AND r.received_at < ? AND r.received_at <= ?",
                Long.class, entityId, snapshot.returnHighWatermark(), startsAt, endsAt, asOf);
        List<ReturnCohortHeader> headers = jdbc.query("SELECT r.id, r.reference, r.sales_return_id, "
                        + "r.sales_return_reference, r.sales_order_id, r.received_at, "
                        + "(SELECT h.to_status FROM fulfillment_document_history h "
                        + "WHERE h.entity_id = r.entity_id AND h.document_type = 'RETURN' "
                        + "AND h.document_id = r.id AND h.id <= ? AND h.occurred_at <= ? "
                        + "ORDER BY h.id DESC LIMIT 1) AS snapshot_status "
                        + "FROM fulfillment_return_receipt r WHERE r.entity_id = ? AND r.id <= ? "
                        + "AND r.received_at >= ? AND r.received_at < ? AND r.received_at <= ? "
                        + "ORDER BY r.received_at, r.id LIMIT ? OFFSET ?",
                (rs, row) -> {
                    String status = rs.getString("snapshot_status");
                    if (status == null) {
                        throw new IllegalStateException("Fulfillment return has no status in the source snapshot.");
                    }
                    return new ReturnCohortHeader(rs.getLong("id"), rs.getString("reference"),
                            rs.getLong("sales_return_id"), rs.getString("sales_return_reference"),
                            rs.getLong("sales_order_id"), status, instant(rs, "received_at"));
                }, snapshot.historyHighWatermark(), asOf, entityId, snapshot.returnHighWatermark(),
                startsAt, endsAt, asOf, size, (long) page * size);

        Map<Long, List<FulfillmentReceivedReturnLine>> linesByReturn = new LinkedHashMap<>();
        headers.forEach(header -> linesByReturn.put(header.id(), new ArrayList<>()));
        if (!headers.isEmpty()) {
            String placeholders = String.join(",", java.util.Collections.nCopies(headers.size(), "?"));
            List<Object> arguments = new ArrayList<>();
            arguments.add(entityId);
            headers.forEach(header -> arguments.add(header.id()));
            jdbc.query("SELECT return_id, line_number, sales_line_number, sku_code, description, unit_code, quantity "
                            + "FROM fulfillment_return_line WHERE entity_id = ? AND return_id IN (" + placeholders + ") "
                            + "ORDER BY return_id, line_number",
                    (RowCallbackHandler) rs -> {
                        long returnId = rs.getLong("return_id");
                        linesByReturn.get(returnId).add(new FulfillmentReceivedReturnLine(
                                rs.getInt("line_number"), rs.getInt("sales_line_number"),
                                rs.getString("sku_code"), rs.getString("description"),
                                rs.getString("unit_code"), rs.getBigDecimal("quantity")));
                    },
                    arguments.toArray());
        }
        List<FulfillmentReceivedReturn> entries = headers.stream().map(header -> {
            List<FulfillmentReceivedReturnLine> lines = linesByReturn.get(header.id());
            if (lines.isEmpty()) {
                throw new IllegalStateException("Fulfillment return has no physical receipt lines.");
            }
            return new FulfillmentReceivedReturn(header.id(), header.reference(), header.salesReturnId(),
                    header.salesReturnReference(), header.salesOrderId(), header.status(), header.receivedAt(), lines);
        }).toList();
        boolean hasNext = page < MAX_RETURN_COHORT_PAGE && (long) (page + 1) * size < total;
        boolean complete = total <= (long) (MAX_RETURN_COHORT_PAGE + 1) * size;
        return new FulfillmentReceivedReturnCohortPage(entityId, snapshot.startsAtInclusive(),
                snapshot.endsAtExclusive(), snapshot.asOf(), snapshot.returnHighWatermark(),
                snapshot.historyHighWatermark(), snapshotToken, page, size, total, hasNext, complete, entries);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public void inspectReturnLine(Actor actor, long entityId, long returnId, int lineNumber,
                                  ReturnCondition condition, String notes) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        ReturnHeader receipt = returnHeader(entityId, returnId);
        String note = required(notes, 240, "inspection notes");
        if (condition == null || condition == ReturnCondition.PENDING) {
            throw new IllegalArgumentException("Inspection must classify the line as restockable or damaged.");
        }
        ReturnLineRow line = returnLine(entityId, returnId, lineNumber);
        if (!"QUARANTINED".equals(receipt.status())) {
            if (line.condition() == condition && note.equals(line.inspectionNotes())) {
                return;
            }
            throw new IllegalArgumentException("Return inspection is closed after disposition.");
        }
        if (line.condition() != ReturnCondition.PENDING) {
            if (line.condition() == condition && note.equals(line.inspectionNotes())) {
                return;
            }
            throw new IllegalArgumentException("An inspected return line cannot be reclassified.");
        }
        jdbc.update("UPDATE fulfillment_return_line SET inspection_condition = ?, inspection_notes = ? "
                        + "WHERE entity_id = ? AND return_id = ? AND line_number = ?",
                condition.name(), note, entityId, returnId, lineNumber);
        boolean complete = jdbc.queryForObject("SELECT COUNT(*) FROM fulfillment_return_line "
                + "WHERE entity_id = ? AND return_id = ? AND inspection_condition = 'PENDING'",
                Integer.class, entityId, returnId) == 0;
        if (complete) {
            jdbc.update("UPDATE fulfillment_return_receipt SET status = 'INSPECTED' "
                    + "WHERE entity_id = ? AND id = ?", entityId, returnId);
        }
        history(actor, entityId, "RETURN", returnId, "QUARANTINED",
                complete ? "INSPECTED" : "QUARANTINED", note);
        audit(actor, "Fulfillment return line inspected: " + receipt.reference() + " line " + lineNumber);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public void postReturnDisposition(Actor actor, long entityId, long returnId,
                                      long destinationBinId, LocalDate date) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        ReturnHeader receipt = returnHeader(entityId, returnId);
        if (date == null) {
            throw new IllegalArgumentException("Inventory disposition date is required.");
        }
        if ("POSTED".equals(receipt.status())) {
            for (FulfillmentStockEffect effect : returnStockEffects(actor, entityId, returnId)) {
                if (!effect.movementDate().equals(date) || effect.binId() != destinationBinId) {
                    throw new IllegalArgumentException("Return disposition already belongs to a different date or bin.");
                }
            }
            return;
        }
        requireStatus(receipt.status(), "INSPECTED", "All return lines must be inspected before disposition.");
        LocalDate movementDate = date;
        List<ReturnLineRow> lines = returnLines(entityId, returnId);
        for (ReturnLineRow line : lines) {
            boolean restockable = line.condition() == ReturnCondition.RESTOCKABLE;
            BigDecimal remaining = line.quantity();
            List<IssueAllocationRow> sources = issueAllocations(entityId, receipt.salesOrderId(),
                    line.salesLineNumber());
            int allocationNumber = 0;
            for (IssueAllocationRow source : sources) {
                if (remaining.signum() == 0) {
                    break;
                }
                BigDecimal available = source.quantity().subtract(source.returnedQuantity());
                if (available.signum() <= 0) {
                    continue;
                }
                BigDecimal quantity = remaining.min(available);
                String movementReference = "FR-" + sha256(entityId + "|" + returnId + "|"
                        + line.lineNumber() + "|" + (++allocationNumber)).substring(0, 16);
                long movementId = inventory.receiveReturn(actor, entityId, movementReference,
                        source.movementId(), source.movementLineNumber(), destinationBinId, quantity,
                        movementDate, restockable, line.inspectionNotes());
                jdbc.update("UPDATE fulfillment_shipment_issue_allocation SET returned_quantity = returned_quantity + ? "
                                + "WHERE entity_id = ? AND shipment_id = ? AND wave_line_number = ? "
                                + "AND movement_line_number = ? AND returned_quantity + ? <= quantity",
                        quantity, entityId, source.shipmentId(), source.waveLineNumber(),
                        source.movementLineNumber(), quantity);
                jdbc.update("INSERT INTO fulfillment_return_action "
                                + "(entity_id, return_id, return_line_number, shipment_id, wave_line_number, "
                                + "movement_line_number, inventory_movement_id, quantity, restockable) "
                                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                        entityId, returnId, line.lineNumber(), source.shipmentId(), source.waveLineNumber(),
                        source.movementLineNumber(), movementId, quantity, restockable);
                remaining = remaining.subtract(quantity);
            }
            if (remaining.signum() != 0) {
                throw new IllegalArgumentException("Insufficient unreturned shipment trace for return line "
                        + line.salesLineNumber() + ".");
            }
        }
        jdbc.update("UPDATE fulfillment_return_receipt SET status = 'POSTED' WHERE entity_id = ? AND id = ?",
                entityId, returnId);
        history(actor, entityId, "RETURN", returnId, "INSPECTED", "POSTED",
                "Resalable goods were received into Inventory; damaged goods were scrapped from quarantine.");
        audit(actor, "Fulfillment return disposition posted: " + receipt.reference());
    }

    /** {@inheritDoc} */
    @Override
    public List<FulfillmentStockEffect> shipmentStockEffects(Actor actor, long entityId, long shipmentId) {
        authorizeRead(actor, entityId);
        ShipmentHeader shipment = shipmentHeader(entityId, shipmentId);
        String currency = platform.legalEntity(actor, entityId).currency();
        List<ShipmentStockSource> sources = jdbc.query("SELECT a.inventory_movement_id, a.movement_line_number, "
                        + "a.quantity, l.sales_line_number FROM fulfillment_shipment_issue_allocation a "
                        + "JOIN fulfillment_shipment_line l ON l.entity_id = a.entity_id "
                        + "AND l.shipment_id = a.shipment_id AND l.wave_line_number = a.wave_line_number "
                        + "WHERE a.entity_id = ? AND a.shipment_id = ? ORDER BY a.wave_line_number, a.movement_line_number",
                (rs, row) -> new ShipmentStockSource(rs.getLong("inventory_movement_id"),
                        rs.getInt("movement_line_number"), rs.getBigDecimal("quantity"),
                        rs.getInt("sales_line_number")), entityId, shipmentId);
        if (sources.isEmpty() && Set.of("CONFIRMED", "IN_TRANSIT", "EXCEPTION", "DELIVERED").contains(shipment.status())) {
            throw new IllegalStateException("Confirmed shipment has no physical issue evidence.");
        }
        List<FulfillmentStockEffect> effects = new ArrayList<>();
        for (ShipmentStockSource source : sources) {
            InventoryMovement movement = inventory.movement(actor, entityId, source.movementId());
            var line = movement.lines().stream().filter(item -> item.lineNumber() == source.lineNumber())
                    .findFirst().orElseThrow(() -> new IllegalStateException("Shipment issue line is missing."));
            if (line.fromBinId() == null || line.toBinId() != null || line.quantity().compareTo(source.quantity()) != 0) {
                throw new IllegalStateException("Shipment issue evidence does not match the captured quantity.");
            }
            effects.add(new FulfillmentStockEffect(entityId, shipmentId, null, source.salesLineNumber(),
                    movement.id(), line.lineNumber(), movement.id(), line.lineNumber(), line.skuId(), line.sku(),
                    line.unitCode(), line.batchCode(), line.serialCode(), line.quantity(), line.quantity().negate(), line.extendedCost().negate(),
                    currency, movement.movementDate(), line.fromBinId(), StockEffectType.SHIPMENT_ISSUE));
        }
        return List.copyOf(effects);
    }

    /** {@inheritDoc} */
    @Override
    public List<FulfillmentStockEffect> returnStockEffects(Actor actor, long entityId, long returnId) {
        authorizeRead(actor, entityId);
        ReturnHeader receipt = returnHeader(entityId, returnId);
        String currency = platform.legalEntity(actor, entityId).currency();
        List<ReturnStockSource> sources = jdbc.query("SELECT r.shipment_id, r.inventory_movement_id, r.quantity, "
                        + "r.restockable, a.inventory_movement_id AS source_issue_id, r.movement_line_number, "
                        + "l.sales_line_number FROM fulfillment_return_action r "
                        + "JOIN fulfillment_shipment_issue_allocation a ON a.entity_id = r.entity_id "
                        + "AND a.shipment_id = r.shipment_id AND a.wave_line_number = r.wave_line_number "
                        + "AND a.movement_line_number = r.movement_line_number "
                        + "JOIN fulfillment_return_line l ON l.entity_id = r.entity_id AND l.return_id = r.return_id "
                        + "AND l.line_number = r.return_line_number WHERE r.entity_id = ? AND r.return_id = ? "
                        + "ORDER BY r.return_line_number, r.shipment_id, r.wave_line_number, r.movement_line_number",
                (rs, row) -> new ReturnStockSource(rs.getLong("shipment_id"), rs.getLong("inventory_movement_id"),
                        rs.getBigDecimal("quantity"), rs.getBoolean("restockable"), rs.getLong("source_issue_id"),
                        rs.getInt("movement_line_number"), rs.getInt("sales_line_number")), entityId, returnId);
        if (sources.isEmpty() && "POSTED".equals(receipt.status())) {
            throw new IllegalStateException("Posted return has no physical disposition evidence.");
        }
        List<FulfillmentStockEffect> effects = new ArrayList<>();
        for (ReturnStockSource source : sources) {
            InventoryMovement movement = inventory.movement(actor, entityId, source.movementId());
            if (!"RETURN".equals(movement.sourceType()) || movement.lines().size() != 1) {
                throw new IllegalStateException("Return disposition is not an Inventory return event.");
            }
            var line = movement.lines().getFirst();
            if (line.toBinId() == null || line.quantity().compareTo(source.quantity()) != 0) {
                throw new IllegalStateException("Return disposition evidence does not match captured quantity.");
            }
            effects.add(new FulfillmentStockEffect(entityId, source.shipmentId(), returnId, source.salesLineNumber(),
                    movement.id(), line.lineNumber(), source.issueMovementId(), source.issueLineNumber(),
                    line.skuId(), line.sku(), line.unitCode(), line.batchCode(), line.serialCode(), line.quantity(), source.restockable()
                    ? line.quantity() : BigDecimal.ZERO.setScale(6), source.restockable()
                    ? line.extendedCost() : BigDecimal.ZERO.setScale(2), currency, movement.movementDate(),
                    line.toBinId(), source.restockable() ? StockEffectType.RETURN_RESTOCK : StockEffectType.RETURN_SCRAP));
        }
        return List.copyOf(effects);
    }

    /** Captured shipment linkage; Inventory remains authoritative for quantity/cost snapshots. */
    private record ShipmentStockSource(long movementId, int lineNumber, BigDecimal quantity, int salesLineNumber) {}

    /** Captured return linkage to its compensating Inventory event and original issue line. */
    private record ReturnStockSource(long shipmentId, long movementId, BigDecimal quantity, boolean restockable,
                                     long issueMovementId, int issueLineNumber, int salesLineNumber) {}

    /** {@inheritDoc} */
    @Override
    public Shipment shipment(Actor actor, long entityId, long shipmentId) {
        authorizeRead(actor, entityId);
        ShipmentHeader header = shipmentHeader(entityId, shipmentId);
        List<Parcel> parcels = jdbc.query("SELECT id, reference, packaging, weight_kg, length_cm, width_cm, height_cm "
                        + "FROM fulfillment_parcel WHERE entity_id = ? AND shipment_id = ? ORDER BY id",
                (rs, row) -> {
                    long parcelId = rs.getLong("id");
                    List<ParcelLine> lines = jdbc.query("SELECT p.wave_line_number, l.sku_code, l.description, "
                                    + "l.unit_code, p.quantity FROM fulfillment_parcel_line p "
                                    + "JOIN fulfillment_shipment_line l ON l.entity_id = p.entity_id "
                                    + "AND l.shipment_id = p.shipment_id AND l.wave_line_number = p.wave_line_number "
                                    + "WHERE p.entity_id = ? AND p.parcel_id = ? ORDER BY p.wave_line_number",
                            (line, lineRow) -> new ParcelLine(line.getInt("wave_line_number"),
                                    line.getString("sku_code"), line.getString("description"),
                                    line.getString("unit_code"), line.getBigDecimal("quantity")),
                            entityId, parcelId);
                    return new Parcel(parcelId, rs.getString("reference"), rs.getString("packaging"),
                            rs.getBigDecimal("weight_kg"), rs.getBigDecimal("length_cm"),
                            rs.getBigDecimal("width_cm"), rs.getBigDecimal("height_cm"), lines);
                }, entityId, shipmentId);
        List<ShippingRate> rates = jdbc.query("SELECT id, carrier, service, currency, amount, formula, quoted_at "
                        + "FROM fulfillment_rate_quote WHERE entity_id = ? AND shipment_id = ? "
                        + "ORDER BY quote_batch DESC, id",
                (rs, row) -> new ShippingRate(rs.getLong("id"), rs.getString("carrier"),
                        rs.getString("service"), rs.getString("currency"), rs.getBigDecimal("amount"),
                        rs.getString("formula"), instant(rs, "quoted_at")), entityId, shipmentId);
        List<TrackingEvent> events = jdbc.query("SELECT id, carrier_event_id, event_type, occurred_at, detail, "
                        + "recipient_name, proof_reference FROM fulfillment_tracking_event "
                        + "WHERE entity_id = ? AND shipment_id = ? ORDER BY occurred_at, id",
                (rs, row) -> new TrackingEvent(rs.getLong("id"), rs.getString("carrier_event_id"),
                        TrackingEventType.valueOf(rs.getString("event_type")), instant(rs, "occurred_at"),
                        rs.getString("detail"), rs.getString("recipient_name"), rs.getString("proof_reference")),
                entityId, shipmentId);
        List<ShipmentException> exceptions = jdbc.query("SELECT id, exception_type, detail, status, resolution, "
                        + "opened_at, resolved_at FROM fulfillment_shipment_exception "
                        + "WHERE entity_id = ? AND shipment_id = ? ORDER BY opened_at, id",
                (rs, row) -> new ShipmentException(rs.getLong("id"), rs.getString("exception_type"),
                        rs.getString("detail"), rs.getString("status"), rs.getString("resolution"),
                        instant(rs, "opened_at"), instant(rs, "resolved_at")), entityId, shipmentId);
        return new Shipment(header.id(), header.entityId(), header.reference(), header.waveId(),
                header.waveReference(), header.salesOrderId(), header.salesOrderReference(), header.status(),
                header.recipient(), header.address(), header.city(), header.postalCode(), header.countryCode(),
                header.carrier(), header.service(), header.currency(), header.selectedRateId(),
                header.trackingNumber(), header.createdAt(), parcels, rates, events, exceptions,
                historyFor(actor, entityId, "SHIPMENT", shipmentId));
    }

    /** {@inheritDoc} */
    @Override
    public FulfillmentPage<Shipment> searchShipments(Actor actor, long entityId, String text,
                                                      ShipmentStatus status, int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text, page, size);
        String query = optional(text);
        String state = status == null ? null : status.name();
        long total = jdbc.queryForObject("SELECT COUNT(*) FROM fulfillment_shipment s "
                        + "JOIN fulfillment_pick_wave w ON w.entity_id = s.entity_id AND w.id = s.wave_id "
                        + "WHERE s.entity_id = ? AND (? IS NULL OR s.status = ?) "
                        + "AND (? = '' OR LOCATE(LOWER(?), LOWER(s.reference)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(s.sales_order_reference)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(w.reference)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(s.recipient)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(COALESCE(s.tracking_number, ''))) > 0 "
                        + "OR EXISTS (SELECT 1 FROM fulfillment_shipment_line l WHERE l.entity_id = s.entity_id "
                        + "AND l.shipment_id = s.id AND LOCATE(LOWER(?), LOWER(l.sku_code)) > 0))",
                Long.class, entityId, state, state, query, query, query, query, query, query, query);
        List<Long> ids = jdbc.queryForList("SELECT s.id FROM fulfillment_shipment s "
                        + "JOIN fulfillment_pick_wave w ON w.entity_id = s.entity_id AND w.id = s.wave_id "
                        + "WHERE s.entity_id = ? AND (? IS NULL OR s.status = ?) "
                        + "AND (? = '' OR LOCATE(LOWER(?), LOWER(s.reference)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(s.sales_order_reference)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(w.reference)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(s.recipient)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(COALESCE(s.tracking_number, ''))) > 0 "
                        + "OR EXISTS (SELECT 1 FROM fulfillment_shipment_line l WHERE l.entity_id = s.entity_id "
                        + "AND l.shipment_id = s.id AND LOCATE(LOWER(?), LOWER(l.sku_code)) > 0)) "
                        + "ORDER BY s.created_at DESC, s.id DESC LIMIT ? OFFSET ?",
                Long.class, entityId, state, state, query, query, query, query, query, query, query, size, page * size);
        return new FulfillmentPage<>(ids.stream().map(id -> shipment(actor, entityId, id)).toList(),
                total, (page + 1L) * size < total);
    }

    @Override
    @Transactional
    public FulfillmentDeliveryEvidenceSnapshot openDeliveredEvidenceSnapshot(Actor actor, long entityId,
                                                                             Instant asOf) {
        authorizeRead(actor, entityId);
        if (asOf == null) {
            throw new IllegalArgumentException("A delivered-evidence cutoff is required.");
        }
        offsetDateTime(asOf);
        lockEntity(entityId);
        long eventHighWatermark = jdbc.queryForObject("SELECT COALESCE(MAX(id), 0) "
                + "FROM fulfillment_tracking_event WHERE entity_id = ?", Long.class, entityId);
        String token = deliveredEvidenceToken(entityId, asOf, eventHighWatermark);
        return new FulfillmentDeliveryEvidenceSnapshot(entityId, asOf, eventHighWatermark, token);
    }

    @Override
    @Transactional(readOnly = true)
    public DeliveredShipmentEvidencePage searchDeliveredEvidence(Actor actor, long entityId, long skuId,
                                                                  String batchCode, String serialCode,
                                                                  String snapshotToken, int page, int size) {
        authorizeRead(actor, entityId);
        validateEvidencePage(page, size);
        DeliverySnapshotClaim snapshot = deliverySnapshotClaim(snapshotToken, entityId);
        String code = exactIdentityCode(batchCode, "batch/serial code");
        String serial = serialCode == null ? null : exactIdentityCode(serialCode, "serial code");
        if (serial != null && !serial.equals(code)) {
            throw new IllegalArgumentException("Serial trace must use the exact stored batch and serial code.");
        }

        var inventoryTrace = inventory.traceBatch(actor, entityId, skuId, code, 0, 1);
        if (inventoryTrace.entries().isEmpty()) {
            return deliveredEvidencePage(entityId, skuId, code, serial, snapshot, snapshotToken,
                    page, size, 0, false, DeliveredEvidenceCompleteness.UNAVAILABLE, List.of());
        }
        var identity = inventoryTrace.entries().getFirst().line();
        if (identity.skuId() != skuId || !code.equals(identity.batchCode())
                || !Objects.equals(serial, identity.serialCode())) {
            throw new IllegalArgumentException("Batch/serial identity does not match the stored Inventory identity.");
        }
        if ("@BULK".equals(code)) {
            return deliveredEvidencePage(entityId, skuId, code, null, snapshot, snapshotToken,
                    page, size, 0, false, DeliveredEvidenceCompleteness.UNTRACEABLE, List.of());
        }

        OffsetDateTime cutoff = offsetDateTime(snapshot.asOf());
        String from = " FROM fulfillment_shipment_issue_allocation a "
                + "JOIN fulfillment_shipment_line sl ON sl.entity_id = a.entity_id "
                + "AND sl.shipment_id = a.shipment_id AND sl.wave_line_number = a.wave_line_number "
                + "JOIN fulfillment_shipment s ON s.entity_id = a.entity_id AND s.id = a.shipment_id "
                + "JOIN fulfillment_delivery_proof dp ON dp.entity_id = s.entity_id AND dp.shipment_id = s.id "
                + "JOIN fulfillment_tracking_event te ON te.entity_id = dp.entity_id "
                + "AND te.shipment_id = dp.shipment_id AND te.event_type = 'DELIVERED'";
        String criteria = " WHERE a.entity_id = ? AND sl.sku_code = ? AND a.batch_code = ? "
                + (serial == null ? "AND a.serial_code IS NULL " : "AND a.serial_code = ? ")
                + "AND s.status = 'DELIVERED' AND s.confirmed_at <= ? AND te.id <= ? "
                + "AND te.created_at <= ? AND te.occurred_at <= ? "
                + "AND dp.delivered_at = te.occurred_at AND dp.recipient_name = te.recipient_name "
                + "AND dp.proof_reference = te.proof_reference AND dp.detail = te.detail "
                + "AND te.recipient_name IS NOT NULL AND LENGTH(TRIM(te.recipient_name)) > 0 "
                + "AND te.proof_reference IS NOT NULL AND LENGTH(TRIM(te.proof_reference)) > 0";
        List<Object> arguments = new ArrayList<>();
        arguments.add(entityId);
        arguments.add(identity.sku());
        arguments.add(code);
        if (serial != null) {
            arguments.add(serial);
        }
        arguments.add(cutoff);
        arguments.add(snapshot.trackingEventHighWatermark());
        arguments.add(cutoff);
        arguments.add(cutoff);
        Object[] queryArguments = arguments.toArray();
        long total = jdbc.queryForObject("SELECT COUNT(*)" + from + criteria, Long.class, queryArguments);
        String query = "SELECT s.id AS shipment_id, s.reference AS shipment_reference, "
                + "s.sales_order_id, s.sales_order_reference, sl.wave_line_number, sl.sales_line_number, "
                + "a.inventory_movement_id, a.movement_line_number, a.quantity, a.batch_code, a.serial_code, "
                + "te.id AS delivery_event_id, te.occurred_at AS delivered_at, te.created_at AS evidence_recorded_at, "
                + "te.recipient_name, te.proof_reference, te.detail AS delivery_detail" + from + criteria
                + " ORDER BY te.id DESC, s.id DESC, sl.wave_line_number, a.movement_line_number "
                + "LIMIT ? OFFSET ?";
        List<Object> pageArguments = new ArrayList<>(arguments);
        pageArguments.add(size);
        pageArguments.add((long) page * size);
        List<DeliveredEvidenceSource> sources = jdbc.query(query, (rs, row) -> new DeliveredEvidenceSource(
                rs.getLong("shipment_id"), rs.getString("shipment_reference"),
                rs.getLong("sales_order_id"), rs.getString("sales_order_reference"),
                rs.getInt("wave_line_number"), rs.getInt("sales_line_number"),
                rs.getLong("inventory_movement_id"), rs.getInt("movement_line_number"),
                rs.getBigDecimal("quantity"), rs.getString("batch_code"), rs.getString("serial_code"),
                rs.getLong("delivery_event_id"), instant(rs, "delivered_at"),
                instant(rs, "evidence_recorded_at"), rs.getString("recipient_name"),
                rs.getString("proof_reference"), rs.getString("delivery_detail")), pageArguments.toArray());

        Map<Long, List<FulfillmentStockEffect>> effectsByShipment = new HashMap<>();
        Map<Long, SalesOrder> ordersById = new HashMap<>();
        Map<Long, InventoryMovement> movementsById = new HashMap<>();
        List<DeliveredShipmentEvidence> entries = new ArrayList<>();
        for (DeliveredEvidenceSource source : sources) {
            List<FulfillmentStockEffect> effects = effectsByShipment.computeIfAbsent(source.shipmentId(), id -> {
                try {
                    return shipmentStockEffects(actor, entityId, id);
                } catch (IllegalArgumentException ex) {
                    throw new IllegalStateException("Delivered shipment has inconsistent Inventory issue evidence.", ex);
                }
            });
            FulfillmentStockEffect effect = effects.stream()
                    .filter(item -> item.inventoryMovementId() == source.inventoryMovementId()
                            && item.inventoryMovementLineNumber() == source.movementLineNumber())
                    .findFirst().orElseThrow(() -> new IllegalStateException(
                            "Delivered shipment link has no matching Inventory issue line."));
            if (effect.type() != StockEffectType.SHIPMENT_ISSUE || effect.skuId() != skuId
                    || effect.salesLineNumber() != source.salesLineNumber()
                    || !effect.batchCode().equals(source.batchCode())
                    || !Objects.equals(effect.serialCode(), source.serialCode())
                    || effect.quantity().compareTo(source.quantity()) != 0) {
                throw new IllegalStateException("Delivered shipment link conflicts with Inventory issue evidence.");
            }
            SalesOrder order = ordersById.computeIfAbsent(source.salesOrderId(), id -> deliverySalesOrder(
                    actor, entityId, id, source.salesOrderReference()));
            SalesOrderLine orderLine = order.lines().stream()
                    .filter(line -> line.lineNumber() == source.salesLineNumber()).findFirst()
                    .orElseThrow(() -> new IllegalStateException("Delivered shipment has no matching Sales line."));
            if (orderLine.skuId() != skuId || !order.reference().equals(source.salesOrderReference())) {
                throw new IllegalStateException("Delivered shipment link conflicts with its Sales order snapshot.");
            }
            if (!orderLine.skuCode().equals(effect.sku())) {
                throw new IllegalStateException("Delivered shipment SKU conflicts with its Sales line snapshot.");
            }
            InventoryMovement movement = movementsById.computeIfAbsent(effect.inventoryMovementId(),
                    id -> inventory.movement(actor, entityId, id));
            if (movement.entityId() != entityId || !"RESERVATION".equals(movement.sourceType())) {
                throw new IllegalStateException("Delivered shipment does not reference an Inventory reservation issue.");
            }
            var movementLine = movement.lines().stream()
                    .filter(line -> line.lineNumber() == effect.inventoryMovementLineNumber()).findFirst()
                    .orElseThrow(() -> new IllegalStateException("Delivered Inventory issue line disappeared."));
            if (movementLine.skuId() != skuId || !movementLine.batchCode().equals(code)
                    || !Objects.equals(movementLine.serialCode(), serial)
                    || movementLine.quantity().compareTo(source.quantity()) != 0) {
                throw new IllegalStateException("Delivered Inventory issue line conflicts with the requested identity.");
            }
            entries.add(new DeliveredShipmentEvidence(entityId, source.shipmentId(), source.shipmentReference(),
                    ShipmentStatus.DELIVERED, source.waveLineNumber(), order.id(), order.reference(),
                    source.salesLineNumber(), order.accountId(), order.accountName(), effect.inventoryMovementId(),
                    effect.inventoryMovementLineNumber(), effect.skuId(), effect.sku(), movementLine.productName(),
                    effect.unitCode(), effect.batchCode(), effect.serialCode(), effect.quantity(),
                    effect.movementDate(), source.deliveryEventId(), source.deliveredAt(),
                    source.evidenceRecordedAt(), source.recipientName(), source.proofReference(),
                    source.deliveryDetail()));
        }
        boolean hasNext = page < MAX_EVIDENCE_PAGE && (long) (page + 1) * size < total;
        long maximumRows = (long) (MAX_EVIDENCE_PAGE + 1) * size;
        DeliveredEvidenceCompleteness completeness = total > maximumRows
                ? DeliveredEvidenceCompleteness.INCOMPLETE : DeliveredEvidenceCompleteness.COMPLETE;
        return deliveredEvidencePage(entityId, skuId, code, serial, snapshot, snapshotToken,
                page, size, total, hasNext, completeness, entries);
    }

    private List<ShippingRate> ratesByKey(Actor actor, long entityId, long shipmentId, String key) {
        authorizeRead(actor, entityId);
        return jdbc.query("SELECT id, carrier, service, currency, amount, formula, quoted_at "
                        + "FROM fulfillment_rate_quote WHERE entity_id = ? AND shipment_id = ? AND request_key = ? "
                        + "ORDER BY id",
                (rs, row) -> new ShippingRate(rs.getLong("id"), rs.getString("carrier"),
                        rs.getString("service"), rs.getString("currency"), rs.getBigDecimal("amount"),
                        rs.getString("formula"), instant(rs, "quoted_at")), entityId, shipmentId, key);
    }

    private ShippingRate rate(Actor actor, long entityId, long shipmentId, long rateId) {
        authorizeRead(actor, entityId);
        return jdbc.query("SELECT id, carrier, service, currency, amount, formula, quoted_at "
                        + "FROM fulfillment_rate_quote WHERE entity_id = ? AND shipment_id = ? AND id = ?",
                (rs, row) -> new ShippingRate(rs.getLong("id"), rs.getString("carrier"),
                        rs.getString("service"), rs.getString("currency"), rs.getBigDecimal("amount"),
                        rs.getString("formula"), instant(rs, "quoted_at")), entityId, shipmentId, rateId)
                .stream().findFirst().orElseThrow(() -> new IllegalArgumentException("Carrier rate was not found."));
    }

    private long insertException(Actor actor, long entityId, long shipmentId, String type, String detail) {
        if (jdbc.queryForObject("SELECT COUNT(*) FROM fulfillment_shipment_exception "
                + "WHERE entity_id = ? AND shipment_id = ? AND status = 'OPEN'",
                Integer.class, entityId, shipmentId) > 0) {
            throw new IllegalArgumentException("Resolve the current open exception before opening another.");
        }
        return insertId("INSERT INTO fulfillment_shipment_exception "
                        + "(entity_id, shipment_id, exception_type, detail, status) "
                        + "VALUES (?, ?, ?, ?, 'OPEN')",
                entityId, shipmentId, type, detail);
    }

    private void history(Actor actor, long entityId, String documentType, long documentId,
                        String fromStatus, String toStatus, String detail) {
        jdbc.update("INSERT INTO fulfillment_document_history "
                        + "(entity_id, document_type, document_id, from_status, to_status, detail, actor_id) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?)",
                entityId, documentType, documentId, fromStatus, toStatus, required(detail, 240, "history detail"),
                actor.id());
    }

    private List<FulfillmentHistory> historyFor(Actor actor, long entityId, String type, long documentId) {
        authorizeRead(actor, entityId);
        return jdbc.query("SELECT document_type, document_id, from_status, to_status, detail, actor_id, occurred_at "
                        + "FROM fulfillment_document_history WHERE entity_id = ? AND document_type = ? "
                        + "AND document_id = ? ORDER BY occurred_at, id",
                (rs, row) -> new FulfillmentHistory(rs.getString("document_type"), rs.getLong("document_id"),
                        rs.getString("from_status"), rs.getString("to_status"), rs.getString("detail"),
                        rs.getString("actor_id"), instant(rs, "occurred_at")),
                entityId, type, documentId);
    }

    private WaveHeader waveHeader(long entityId, long waveId) {
        return jdbc.query("SELECT w.id, w.entity_id, w.reference, w.sales_order_id, w.sales_order_reference, "
                        + "w.status, w.created_at FROM fulfillment_pick_wave w "
                        + "WHERE w.entity_id = ? AND w.id = ?",
                (rs, row) -> new WaveHeader(rs.getLong("id"), rs.getLong("entity_id"),
                        rs.getString("reference"), rs.getLong("sales_order_id"),
                        rs.getString("sales_order_reference"), rs.getString("status"),
                        instant(rs, "created_at")), entityId, waveId)
                .stream().findFirst().orElseThrow(() -> new IllegalArgumentException("Pick wave was not found."));
    }

    private ShipmentHeader shipmentHeader(long entityId, long shipmentId) {
        return jdbc.query("SELECT s.id, s.entity_id, s.reference, s.wave_id, w.reference AS wave_reference, "
                        + "s.sales_order_id, s.sales_order_reference, s.recipient, s.address, s.city, s.postal_code, "
                        + "s.country_code, s.status, s.carrier, s.service, s.currency, s.selected_rate_id, "
                        + "s.tracking_number, s.created_at FROM fulfillment_shipment s "
                        + "JOIN fulfillment_pick_wave w ON w.entity_id = s.entity_id AND w.id = s.wave_id "
                        + "WHERE s.entity_id = ? AND s.id = ?",
                (rs, row) -> new ShipmentHeader(rs.getLong("id"), rs.getLong("entity_id"),
                        rs.getString("reference"), rs.getLong("wave_id"), rs.getString("wave_reference"),
                        rs.getLong("sales_order_id"), rs.getString("sales_order_reference"),
                        rs.getString("recipient"), rs.getString("address"), rs.getString("city"),
                        rs.getString("postal_code"), rs.getString("country_code"), rs.getString("status"),
                        rs.getString("carrier"), rs.getString("service"), rs.getString("currency"),
                        nullableLong(rs, "selected_rate_id"), rs.getString("tracking_number"),
                        instant(rs, "created_at")), entityId, shipmentId)
                .stream().findFirst().orElseThrow(() -> new IllegalArgumentException("Shipment was not found."));
    }

    private ReturnHeader returnHeader(long entityId, long returnId) {
        return jdbc.query("SELECT id, entity_id, reference, sales_return_id, sales_return_reference, "
                        + "sales_order_id, status, reason, received_at FROM fulfillment_return_receipt "
                        + "WHERE entity_id = ? AND id = ?",
                (rs, row) -> new ReturnHeader(rs.getLong("id"), rs.getLong("entity_id"),
                        rs.getString("reference"), rs.getLong("sales_return_id"),
                        rs.getString("sales_return_reference"), rs.getLong("sales_order_id"),
                        rs.getString("status"), rs.getString("reason"), instant(rs, "received_at")),
                entityId, returnId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Fulfillment return receipt was not found."));
    }

    private WaveLineRow waveLine(long entityId, long waveId, int lineNumber) {
        return jdbc.query("SELECT line_number, sales_reservation_id, inventory_reservation_id, "
                        + "sales_line_number, sku_code, description, unit_code, reserved_quantity, picked_quantity "
                        + "FROM fulfillment_pick_wave_line WHERE entity_id = ? AND wave_id = ? AND line_number = ?",
                (rs, row) -> new WaveLineRow(rs.getInt("line_number"), rs.getLong("sales_reservation_id"),
                        rs.getLong("inventory_reservation_id"), rs.getInt("sales_line_number"),
                        rs.getString("sku_code"), rs.getString("description"), rs.getString("unit_code"),
                        rs.getBigDecimal("reserved_quantity"), rs.getBigDecimal("picked_quantity")),
                entityId, waveId, lineNumber).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Pick-wave line was not found."));
    }

    private ShipmentLineRow shipmentLine(long entityId, long shipmentId, int waveLineNumber) {
        return jdbc.query("SELECT wave_id, wave_line_number, sales_reservation_id, inventory_reservation_id, "
                        + "sales_line_number, sku_code, description, unit_code, quantity, inventory_movement_id "
                        + "FROM fulfillment_shipment_line WHERE entity_id = ? AND shipment_id = ? "
                        + "AND wave_line_number = ?",
                (rs, row) -> new ShipmentLineRow(rs.getLong("wave_id"), rs.getInt("wave_line_number"),
                        rs.getLong("sales_reservation_id"), rs.getLong("inventory_reservation_id"),
                        rs.getInt("sales_line_number"), rs.getString("sku_code"), rs.getString("description"),
                        rs.getString("unit_code"), rs.getBigDecimal("quantity"),
                        nullableLong(rs, "inventory_movement_id")),
                entityId, shipmentId, waveLineNumber).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Shipment line was not found."));
    }

    private List<ShipmentLineRow> shipmentLines(long entityId, long shipmentId) {
        return jdbc.query("SELECT wave_id, wave_line_number, sales_reservation_id, inventory_reservation_id, "
                        + "sales_line_number, sku_code, description, unit_code, quantity, inventory_movement_id "
                        + "FROM fulfillment_shipment_line WHERE entity_id = ? AND shipment_id = ? "
                        + "ORDER BY wave_line_number",
                (rs, row) -> new ShipmentLineRow(rs.getLong("wave_id"), rs.getInt("wave_line_number"),
                        rs.getLong("sales_reservation_id"), rs.getLong("inventory_reservation_id"),
                        rs.getInt("sales_line_number"), rs.getString("sku_code"), rs.getString("description"),
                        rs.getString("unit_code"), rs.getBigDecimal("quantity"),
                        nullableLong(rs, "inventory_movement_id")), entityId, shipmentId);
    }

    private ReturnLineRow returnLine(long entityId, long returnId, int lineNumber) {
        return jdbc.query("SELECT line_number, sales_line_number, sku_code, description, unit_code, quantity, "
                        + "inspection_condition, inspection_notes FROM fulfillment_return_line "
                        + "WHERE entity_id = ? AND return_id = ? AND line_number = ?",
                (rs, row) -> new ReturnLineRow(rs.getInt("line_number"), rs.getInt("sales_line_number"),
                        rs.getString("sku_code"), rs.getString("description"), rs.getString("unit_code"),
                        rs.getBigDecimal("quantity"), ReturnCondition.valueOf(rs.getString("inspection_condition")),
                        rs.getString("inspection_notes")), entityId, returnId, lineNumber)
                .stream().findFirst().orElseThrow(() -> new IllegalArgumentException("Return line was not found."));
    }

    private List<ReturnLineRow> returnLines(long entityId, long returnId) {
        return jdbc.query("SELECT line_number, sales_line_number, sku_code, description, unit_code, quantity, "
                        + "inspection_condition, inspection_notes FROM fulfillment_return_line "
                        + "WHERE entity_id = ? AND return_id = ? ORDER BY line_number",
                (rs, row) -> new ReturnLineRow(rs.getInt("line_number"), rs.getInt("sales_line_number"),
                        rs.getString("sku_code"), rs.getString("description"), rs.getString("unit_code"),
                        rs.getBigDecimal("quantity"), ReturnCondition.valueOf(rs.getString("inspection_condition")),
                        rs.getString("inspection_notes")), entityId, returnId);
    }

    private List<IssueAllocationRow> issueAllocations(long entityId, long salesOrderId, int salesLineNumber) {
        return jdbc.query("SELECT i.shipment_id, i.wave_line_number, i.inventory_movement_id, "
                        + "i.movement_line_number, i.quantity, i.returned_quantity "
                        + "FROM fulfillment_shipment_issue_allocation i "
                        + "JOIN fulfillment_shipment_line sl ON sl.entity_id = i.entity_id "
                        + "AND sl.shipment_id = i.shipment_id AND sl.wave_line_number = i.wave_line_number "
                        + "JOIN fulfillment_shipment s ON s.entity_id = i.entity_id AND s.id = i.shipment_id "
                        + "WHERE i.entity_id = ? AND s.sales_order_id = ? AND sl.sales_line_number = ? "
                        + "ORDER BY s.confirmed_at, i.shipment_id, i.wave_line_number, i.movement_line_number",
                (rs, row) -> new IssueAllocationRow(rs.getLong("shipment_id"), rs.getInt("wave_line_number"),
                        rs.getLong("inventory_movement_id"), rs.getInt("movement_line_number"),
                        rs.getBigDecimal("quantity"), rs.getBigDecimal("returned_quantity")),
                entityId, salesOrderId, salesLineNumber);
    }

    private BigDecimal issuedAvailable(long entityId, long salesOrderId, int salesLineNumber) {
        return issueAllocations(entityId, salesOrderId, salesLineNumber).stream()
                .map(row -> row.quantity().subtract(row.returnedQuantity()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private SalesReservation findSalesReservation(Actor actor, long entityId, long orderId, long reservationId) {
        return sales.reservations(actor, entityId, orderId).stream()
                .filter(row -> row.id() == reservationId).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Sales reservation does not belong to this order."));
    }

    private ExceptionRow exceptionRow(long entityId, long exceptionId) {
        return jdbc.query("SELECT id, shipment_id, exception_type, detail, status, resolution, resolution_notes "
                        + "FROM fulfillment_shipment_exception WHERE entity_id = ? AND id = ?",
                (rs, row) -> new ExceptionRow(rs.getLong("id"), rs.getLong("shipment_id"),
                        rs.getString("exception_type"), rs.getString("detail"), rs.getString("status"),
                        rs.getString("resolution"), rs.getString("resolution_notes")), entityId, exceptionId)
                .stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Shipment exception was not found."));
    }

    private void authorizeRead(Actor actor, long entityId) {
        platform.legalEntity(actor, entityId);
    }

    private void authorizeWrite(Actor actor, long entityId) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only the local administrator may change Fulfillment records.");
        }
        platform.legalEntity(actor, entityId);
    }

    private void lockEntity(long entityId) {
        Integer found = jdbc.query("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE",
                (rs, row) -> rs.getInt(1), entityId).stream().findFirst().orElse(null);
        if (found == null) {
            throw new IllegalArgumentException("Legal entity was not found.");
        }
    }

    private void audit(Actor actor, String message) {
        platform.recordAuditEvent(actor, message);
    }

    private long insertId(String sql, Object... args) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(sql, new String[]{"ID"});
            for (int i = 0; i < args.length; i++) {
                statement.setObject(i + 1, args[i]);
            }
            return statement;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("Database did not return a generated identifier.");
        }
        return key.longValue();
    }

    private Long optionalId(String sql, Object... args) {
        return jdbc.query(sql, (rs, row) -> rs.getLong(1), args).stream().findFirst().orElse(null);
    }

    private static List<Long> normalizedIds(List<Long> values) {
        if (values == null) {
            throw new IllegalArgumentException("Reservation identifiers are required.");
        }
        if (values.stream().anyMatch(id -> id == null || id <= 0)) {
            throw new IllegalArgumentException("Reservation identifiers must be unique positive values.");
        }
        List<Long> ids = values.stream().distinct().sorted().toList();
        if (ids.size() != values.size()) {
            throw new IllegalArgumentException("Reservation identifiers must be unique positive values.");
        }
        return ids;
    }

    private static void validateSearch(String text, int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE || (long) page * size > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Invalid fulfillment search page.");
        }
        if (text != null && text.length() > 80) {
            throw new IllegalArgumentException("Search text must be at most 80 characters.");
        }
    }

    private static void validateEvidencePage(int page, int size) {
        if (page < 0 || page > MAX_EVIDENCE_PAGE || size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Invalid delivered-evidence page.");
        }
    }

    private static void validateReceivedReturnBounds(Instant startsAtInclusive, Instant endsAtExclusive,
                                                      Instant asOf) {
        if (startsAtInclusive == null || endsAtExclusive == null || asOf == null
                || !startsAtInclusive.isBefore(endsAtExclusive)) {
            throw new IllegalArgumentException("A valid received-return interval and cutoff are required.");
        }
        receivedReturnDateTime(startsAtInclusive);
        receivedReturnDateTime(endsAtExclusive);
        receivedReturnDateTime(asOf);
    }

    private static void validateReceivedReturnPage(int page, int size) {
        if (page < 0 || page > MAX_RETURN_COHORT_PAGE || size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Invalid received-return cohort page.");
        }
    }

    private SalesOrder deliverySalesOrder(Actor actor, long entityId, long orderId, String expectedReference) {
        SalesOrder order;
        try {
            order = sales.order(actor, entityId, orderId);
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("Delivered shipment refers to a missing same-entity Sales order.", ex);
        }
        if (order.entityId() != entityId || !order.reference().equals(expectedReference)) {
            throw new IllegalStateException("Delivered shipment conflicts with its Sales order snapshot.");
        }
        if (order.accountId() < 1 || order.accountName() == null || order.accountName().isBlank()) {
            throw new IllegalStateException("Delivered shipment has no valid Sales customer-account snapshot.");
        }
        return order;
    }

    private static DeliveredShipmentEvidencePage deliveredEvidencePage(long entityId, long skuId,
                                                                         String batchCode, String serialCode,
                                                                         DeliverySnapshotClaim snapshot,
                                                                         String snapshotToken, int page, int size,
                                                                         long total, boolean hasNext,
                                                                         DeliveredEvidenceCompleteness completeness,
                                                                         List<DeliveredShipmentEvidence> entries) {
        return new DeliveredShipmentEvidencePage(entityId, skuId, batchCode, serialCode, snapshot.asOf(),
                snapshot.trackingEventHighWatermark(), snapshotToken, page, size, total, hasNext,
                completeness, entries);
    }

    private static String exactIdentityCode(String value, String field) {
        if (value == null || value.isBlank() || value.length() > 60 || !value.equals(value.trim())) {
            throw new IllegalArgumentException("A canonical " + field + " of 1–60 characters is required.");
        }
        return value;
    }

    private static OffsetDateTime offsetDateTime(Instant instant) {
        try {
            return instant.atOffset(ZoneOffset.UTC);
        } catch (DateTimeException ex) {
            throw new IllegalArgumentException("Delivered-evidence cutoff is outside the supported range.", ex);
        }
    }

    private static OffsetDateTime receivedReturnDateTime(Instant instant) {
        try {
            return instant.atOffset(ZoneOffset.UTC);
        } catch (DateTimeException ex) {
            throw new IllegalArgumentException("Received-return cohort time is outside the supported range.", ex);
        }
    }

    private static String receivedReturnSnapshotToken(long entityId, Instant startsAtInclusive,
                                                       Instant endsAtExclusive, Instant asOf,
                                                       long returnHighWatermark, long historyHighWatermark) {
        String payload = "v1|" + entityId + "|" + returnHighWatermark + "|" + historyHighWatermark + "|"
                + startsAtInclusive.getEpochSecond() + "|" + startsAtInclusive.getNano() + "|"
                + endsAtExclusive.getEpochSecond() + "|" + endsAtExclusive.getNano() + "|"
                + asOf.getEpochSecond() + "|" + asOf.getNano();
        return Base64.getUrlEncoder().withoutPadding().encodeToString(payload.getBytes(StandardCharsets.UTF_8));
    }

    private static ReceivedReturnSnapshotClaim receivedReturnSnapshotClaim(String token, long entityId) {
        if (token == null || token.isBlank() || token.length() > 256) {
            throw new IllegalArgumentException("Fulfillment received-return snapshot token is invalid.");
        }
        try {
            String[] fields = new String(Base64.getUrlDecoder().decode(token), StandardCharsets.UTF_8)
                    .split("\\|", -1);
            if (fields.length != 10 || !"v1".equals(fields[0])) {
                throw new IllegalArgumentException("Fulfillment received-return snapshot token is invalid.");
            }
            long tokenEntityId = Long.parseLong(fields[1]);
            long returnHighWatermark = Long.parseLong(fields[2]);
            long historyHighWatermark = Long.parseLong(fields[3]);
            Instant startsAtInclusive = Instant.ofEpochSecond(Long.parseLong(fields[4]), Integer.parseInt(fields[5]));
            Instant endsAtExclusive = Instant.ofEpochSecond(Long.parseLong(fields[6]), Integer.parseInt(fields[7]));
            Instant asOf = Instant.ofEpochSecond(Long.parseLong(fields[8]), Integer.parseInt(fields[9]));
            validateReceivedReturnBounds(startsAtInclusive, endsAtExclusive, asOf);
            if (tokenEntityId < 1 || returnHighWatermark < 0 || historyHighWatermark < 0
                    || tokenEntityId != entityId || !receivedReturnSnapshotToken(tokenEntityId,
                    startsAtInclusive, endsAtExclusive, asOf, returnHighWatermark, historyHighWatermark)
                    .equals(token)) {
                throw new IllegalArgumentException(
                        "Fulfillment received-return snapshot token is invalid or foreign.");
            }
            return new ReceivedReturnSnapshotClaim(startsAtInclusive, endsAtExclusive, asOf,
                    returnHighWatermark, historyHighWatermark);
        } catch (RuntimeException ex) {
            if (ex instanceof IllegalArgumentException illegalArgumentException
                    && illegalArgumentException.getMessage() != null
                    && illegalArgumentException.getMessage().startsWith(
                            "Fulfillment received-return snapshot token")) {
                throw illegalArgumentException;
            }
            throw new IllegalArgumentException("Fulfillment received-return snapshot token is invalid.", ex);
        }
    }

    private static String deliveredEvidenceToken(long entityId, Instant asOf, long eventHighWatermark) {
        String payload = "v1|" + entityId + "|" + eventHighWatermark + "|"
                + asOf.getEpochSecond() + "|" + asOf.getNano();
        return Base64.getUrlEncoder().withoutPadding().encodeToString(payload.getBytes(StandardCharsets.UTF_8));
    }

    private static DeliverySnapshotClaim deliverySnapshotClaim(String token, long entityId) {
        if (token == null || token.isBlank() || token.length() > 160) {
            throw new IllegalArgumentException("Fulfillment delivered-evidence snapshot token is invalid.");
        }
        try {
            String[] fields = new String(Base64.getUrlDecoder().decode(token), StandardCharsets.UTF_8)
                    .split("\\|", -1);
            if (fields.length != 5 || !"v1".equals(fields[0])) {
                throw new IllegalArgumentException("Fulfillment delivered-evidence snapshot token is invalid.");
            }
            long tokenEntityId = Long.parseLong(fields[1]);
            long eventHighWatermark = Long.parseLong(fields[2]);
            Instant asOf = Instant.ofEpochSecond(Long.parseLong(fields[3]), Integer.parseInt(fields[4]));
            offsetDateTime(asOf);
            if (tokenEntityId < 1 || eventHighWatermark < 0 || tokenEntityId != entityId
                    || !deliveredEvidenceToken(tokenEntityId, asOf, eventHighWatermark).equals(token)) {
                throw new IllegalArgumentException("Fulfillment delivered-evidence snapshot token is invalid or foreign.");
            }
            return new DeliverySnapshotClaim(asOf, eventHighWatermark);
        } catch (RuntimeException ex) {
            if (ex instanceof IllegalArgumentException illegalArgumentException
                    && illegalArgumentException.getMessage() != null
                    && illegalArgumentException.getMessage().startsWith(
                            "Fulfillment delivered-evidence snapshot token")) {
                throw illegalArgumentException;
            }
            throw new IllegalArgumentException("Fulfillment delivered-evidence snapshot token is invalid.", ex);
        }
    }

    private static String reference(String value, String field) {
        String normalized = required(value, 40, field).toUpperCase(Locale.ROOT);
        if (!normalized.matches("[A-Z0-9][A-Z0-9._-]*")) {
            throw new IllegalArgumentException("Invalid " + field + ".");
        }
        return normalized;
    }

    private static String code(String value, int maxLength, String field) {
        String normalized = required(value, maxLength, field).toUpperCase(Locale.ROOT);
        if (!normalized.matches("[A-Z0-9][A-Z0-9._-]*")) {
            throw new IllegalArgumentException("Invalid " + field + ".");
        }
        return normalized;
    }

    private static String required(String value, int maxLength, String field) {
        if (value == null || value.isBlank() || value.trim().length() > maxLength) {
            throw new IllegalArgumentException("Invalid " + field + ".");
        }
        return value.trim();
    }

    private static String optional(String value) {
        return value == null ? "" : value.trim();
    }

    private static String optionalBounded(String value, int maxLength, String field) {
        if (value == null || value.isBlank()) {
            return "";
        }
        return required(value, maxLength, field);
    }

    private static BigDecimal positiveQuantity(BigDecimal value, String field) {
        if (value == null || value.signum() <= 0 || value.compareTo(MAX_QUANTITY) > 0) {
            throw new IllegalArgumentException("Invalid " + field + ".");
        }
        try {
            return value.setScale(6, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException(field + " supports at most six decimal places.", ex);
        }
    }

    /**
     * Validates one exact positive measurement against its existing storage precision/range.
     * @param value supplied measurement
     * @param field operator-facing measurement name
     * @param scale supported decimal places, without rounding nonzero digits
     * @param maximum largest representable value in the existing column
     * @return the normalized exact measurement
     * @throws IllegalArgumentException if positivity, range or precision fails
     */
    private static BigDecimal positiveDecimal(BigDecimal value, String field, int scale, BigDecimal maximum) {
        if (value == null || value.signum() <= 0 || value.compareTo(maximum) > 0) {
            throw new IllegalArgumentException(field + " must be positive and no greater than " + maximum + ".");
        }
        try {
            return value.setScale(scale, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException(field + " has excessive precision.", ex);
        }
    }

    private static void requireStatus(String actual, String expected, String message) {
        if (!expected.equals(actual)) {
            throw new IllegalArgumentException(message);
        }
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available.", ex);
        }
    }

    private static Instant instant(java.sql.ResultSet rs, String column) throws java.sql.SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }

    private static Long nullableLong(java.sql.ResultSet rs, String column) throws java.sql.SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }

    private record RateFormula(String carrier, String service, BigDecimal base, BigDecimal perKg) {}
    private record DeliverySnapshotClaim(Instant asOf, long trackingEventHighWatermark) {}
    private record ReceivedReturnSnapshotClaim(Instant startsAtInclusive, Instant endsAtExclusive,
                                               Instant asOf, long returnHighWatermark,
                                               long historyHighWatermark) {}
    private record ReturnCohortHeader(long id, String reference, long salesReturnId,
                                      String salesReturnReference, long salesOrderId,
                                      String status, Instant receivedAt) {}
    private record DeliveredEvidenceSource(long shipmentId, String shipmentReference, long salesOrderId,
                                          String salesOrderReference, int waveLineNumber, int salesLineNumber,
                                          long inventoryMovementId, int movementLineNumber, BigDecimal quantity,
                                          String batchCode, String serialCode, long deliveryEventId,
                                          Instant deliveredAt, Instant evidenceRecordedAt,
                                          String recipientName, String proofReference, String deliveryDetail) {}
    private record WaveHeader(long id, long entityId, String reference, long salesOrderId,
                              String salesOrderReference, String status, Instant createdAt) {}
    private record ShipmentHeader(long id, long entityId, String reference, long waveId, String waveReference,
                                  long salesOrderId, String salesOrderReference, String recipient, String address,
                                  String city, String postalCode, String countryCode, String status,
                                  String carrier, String service, String currency, Long selectedRateId,
                                  String trackingNumber, Instant createdAt) {}
    private record ReturnHeader(long id, long entityId, String reference, long salesReturnId,
                                String salesReturnReference, long salesOrderId, String status,
                                String reason, Instant receivedAt) {}
    private record WaveLineRow(int lineNumber, long salesReservationId, long inventoryReservationId,
                               int salesLineNumber, String skuCode, String description, String unitCode,
                               BigDecimal reservedQuantity, BigDecimal pickedQuantity) {}
    private record ShipmentLineRow(long waveId, int waveLineNumber, long salesReservationId,
                                   long inventoryReservationId, int salesLineNumber, String skuCode,
                                   String description, String unitCode, BigDecimal quantity, Long movementId) {}
    private record ReturnLineRow(int lineNumber, int salesLineNumber, String skuCode, String description,
                                 String unitCode, BigDecimal quantity, ReturnCondition condition,
                                 String inspectionNotes) {}
    private record IssueAllocationRow(long shipmentId, int waveLineNumber, long movementId,
                                      int movementLineNumber, BigDecimal quantity,
                                      BigDecimal returnedQuantity) {}
    private record ExceptionRow(long id, long shipmentId, String type, String detail, String status,
                                String resolution, String resolutionNotes) {}
}
