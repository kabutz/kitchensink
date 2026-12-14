// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.internal;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.AddressType;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmAccount;
import org.kitchensink.erp.crm.api.CrmAccountPage;
import org.kitchensink.erp.crm.api.CrmAddress;
import org.kitchensink.erp.crm.api.CrmAddressHistory;
import org.kitchensink.erp.crm.api.CrmContact;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.transaction.annotation.Transactional;

/** Entity-scoped CRM commands backed by CRM-owned relational tables. */
public class JdbcCrmService implements CrmService {
    private static final Pattern REFERENCE = Pattern.compile("[A-Z0-9][A-Z0-9_-]{0,39}");
    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,39}");
    private static final Pattern EMAIL = Pattern.compile("[^\\s@]+@[^\\s@]+\\.[^\\s@]+");
    private static final Pattern COUNTRY = Pattern.compile("[A-Z]{2}");
    private static final RowMapper<CrmAccount> ACCOUNT_MAPPER = JdbcCrmService::accountRow;
    private static final RowMapper<CrmContact> CONTACT_MAPPER = (rs, row) -> new CrmContact(
            rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("account_id"), rs.getString("name"),
            rs.getString("title"), rs.getString("email"), rs.getString("phone"), rs.getBoolean("marketing_consent"));
    private static final RowMapper<CrmAddress> ADDRESS_MAPPER = (rs, row) -> new CrmAddress(
            rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("account_id"),
            AddressType.valueOf(rs.getString("address_type")), rs.getString("line1"), rs.getString("line2"),
            rs.getString("city"), rs.getString("region"), rs.getString("postal_code"),
            rs.getString("country_code"), rs.getInt("revision"));
    private final JdbcTemplate jdbc;
    private final PlatformService platform;

    /**
     * Creates the CRM service.
     * @param jdbc transaction-aware JDBC access
     * @param platform entity access and shared audit operations
     */
    public JdbcCrmService(JdbcTemplate jdbc, PlatformService platform) {
        this.jdbc = jdbc;
        this.platform = platform;
    }

    @Override
    public CrmAccountPage searchAccounts(Actor actor, long entityId, String text, int page, int size) {
        authorizeRead(actor, entityId);
        if (text == null || text.length() > 100) {
            throw new IllegalArgumentException("Invalid account search text.");
        }
        validatePage(page, size);
        List<CrmAccount> rows = jdbc.query("SELECT * FROM crm_account WHERE entity_id = ? AND "
                        + "(LOCATE(LOWER(?), LOWER(reference)) > 0 OR LOCATE(LOWER(?), LOWER(name)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(COALESCE(customer_identifier, ''))) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(COALESCE(supplier_identifier, ''))) > 0) "
                        + "ORDER BY LOWER(name), id LIMIT ? OFFSET ?",
                ACCOUNT_MAPPER, entityId, text, text, text, text, size + 1, page * size);
        boolean hasNext = rows.size() > size && page < 1000;
        return new CrmAccountPage(hasNext ? rows.subList(0, size) : rows, hasNext);
    }

    @Override
    public CrmAccount account(Actor actor, long entityId, long accountId) {
        authorizeRead(actor, entityId);
        return requireAccount(entityId, accountId, false);
    }

    @Override
    @Transactional
    public long createAccount(Actor actor, long entityId, String reference, String name, AccountType type,
                              Long parentAccountId, String customerIdentifier, String supplierIdentifier) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String normalizedReference = normalizeReference(reference, "account reference");
        String normalizedName = requiredText(name, 120, "account name");
        if (type == null) {
            throw new IllegalArgumentException("Account type is required.");
        }
        String customer = optionalIdentifier(customerIdentifier, "customer identifier");
        String supplier = optionalIdentifier(supplierIdentifier, "supplier identifier");
        if (parentAccountId != null) {
            requireAccount(entityId, parentAccountId, true);
        }
        try {
            jdbc.update("INSERT INTO crm_account (entity_id, reference, name, account_type, parent_account_id, "
                            + "customer_identifier, supplier_identifier) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    entityId, normalizedReference, normalizedName, type.name(), parentAccountId, customer, supplier);
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Account reference or external identifier already exists in this entity.", ex);
        }
        long id = jdbc.queryForObject("SELECT id FROM crm_account WHERE entity_id = ? AND reference = ?",
                Long.class, entityId, normalizedReference);
        audit(actor, "CRM account created: " + normalizedReference + " for entity " + entityId);
        return id;
    }

    @Override
    @Transactional
    public void renameAccount(Actor actor, long entityId, long accountId, String name) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        CrmAccount account = requireAccount(entityId, accountId, true);
        String normalized = requiredText(name, 120, "account name");
        if (!account.name().equals(normalized)) {
            jdbc.update("UPDATE crm_account SET name = ? WHERE entity_id = ? AND id = ?",
                    normalized, entityId, accountId);
            audit(actor, "CRM account renamed: " + account.reference() + " for entity " + entityId);
        }
    }

    @Override
    @Transactional
    public void setAccountParent(Actor actor, long entityId, long accountId, Long parentAccountId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        CrmAccount account = requireAccount(entityId, accountId, true);
        if (parentAccountId != null) {
            requireAccount(entityId, parentAccountId, true);
            if (accountId == parentAccountId || isDescendant(entityId, parentAccountId, accountId)) {
                throw new IllegalArgumentException("Account hierarchy cannot contain a cycle.");
            }
        }
        if (!Objects.equals(account.parentAccountId(), parentAccountId)) {
            jdbc.update("UPDATE crm_account SET parent_account_id = ? WHERE entity_id = ? AND id = ?",
                    parentAccountId, entityId, accountId);
            audit(actor, "CRM account parent changed: " + account.reference() + " for entity " + entityId);
        }
    }

    @Override
    @Transactional
    public void setCreditStatus(Actor actor, long entityId, long accountId, CreditStatus status) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        CrmAccount account = requireAccount(entityId, accountId, true);
        if (status == null) {
            throw new IllegalArgumentException("Credit status is required.");
        }
        if (account.creditStatus() == status) {
            return;
        }
        if (!creditTransitionAllowed(account.creditStatus(), status)) {
            throw new IllegalArgumentException("Credit status transition is not allowed.");
        }
        jdbc.update("UPDATE crm_account SET credit_status = ? WHERE entity_id = ? AND id = ?",
                status.name(), entityId, accountId);
        int revision = jdbc.queryForObject("SELECT COALESCE(MAX(revision), 0) + 1 "
                        + "FROM crm_account_credit_history WHERE entity_id = ? AND account_id = ?",
                Integer.class, entityId, accountId);
        jdbc.update("INSERT INTO crm_account_credit_history "
                        + "(entity_id, account_id, revision, from_status, to_status, changed_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?)",
                entityId, accountId, revision, account.creditStatus().name(), status.name(), actor.id());
        audit(actor, "CRM credit status changed: " + account.reference() + " to " + status
                + " for entity " + entityId);
    }

    @Override
    @Transactional
    public void setAccountMarketingConsent(Actor actor, long entityId, long accountId, boolean allowed) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        CrmAccount account = requireAccount(entityId, accountId, true);
        if (account.marketingConsent() != allowed) {
            jdbc.update("UPDATE crm_account SET marketing_consent = ? WHERE entity_id = ? AND id = ?",
                    allowed, entityId, accountId);
            audit(actor, "CRM account marketing consent changed: " + account.reference() + " for entity " + entityId);
        }
    }

    @Override
    public List<CrmContact> contacts(Actor actor, long entityId, long accountId) {
        authorizeRead(actor, entityId);
        requireAccount(entityId, accountId, false);
        return List.copyOf(jdbc.query("SELECT * FROM crm_contact WHERE entity_id = ? AND account_id = ? ORDER BY id",
                CONTACT_MAPPER, entityId, accountId));
    }

    @Override
    @Transactional
    public long createContact(Actor actor, long entityId, long accountId, String name, String title,
                              String email, String phone, boolean marketingConsent) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        CrmAccount account = requireAccount(entityId, accountId, true);
        ContactValues values = contactValues(name, title, email, phone);
        jdbc.update("INSERT INTO crm_contact (entity_id, account_id, name, title, email, phone, marketing_consent) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?)",
                entityId, accountId, values.name(), values.title(), values.email(), values.phone(), marketingConsent);
        long id = jdbc.queryForObject("SELECT MAX(id) FROM crm_contact WHERE entity_id = ? AND account_id = ?",
                Long.class, entityId, accountId);
        audit(actor, "CRM contact created for account " + account.reference() + " in entity " + entityId);
        return id;
    }

    @Override
    @Transactional
    public void updateContact(Actor actor, long entityId, long accountId, long contactId, String name,
                              String title, String email, String phone) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        CrmAccount account = requireAccount(entityId, accountId, true);
        CrmContact old = requireContact(entityId, accountId, contactId);
        ContactValues values = contactValues(name, title, email, phone);
        if (!old.name().equals(values.name()) || !old.title().equals(values.title())
                || !old.email().equals(values.email()) || !old.phone().equals(values.phone())) {
            jdbc.update("UPDATE crm_contact SET name = ?, title = ?, email = ?, phone = ? "
                            + "WHERE entity_id = ? AND account_id = ? AND id = ?",
                    values.name(), values.title(), values.email(), values.phone(), entityId, accountId, contactId);
            audit(actor, "CRM contact updated for account " + account.reference() + " in entity " + entityId);
        }
    }

    @Override
    @Transactional
    public void setContactMarketingConsent(Actor actor, long entityId, long accountId, long contactId, boolean allowed) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        CrmAccount account = requireAccount(entityId, accountId, true);
        CrmContact contact = requireContact(entityId, accountId, contactId);
        if (contact.marketingConsent() != allowed) {
            jdbc.update("UPDATE crm_contact SET marketing_consent = ? WHERE entity_id = ? AND account_id = ? AND id = ?",
                    allowed, entityId, accountId, contactId);
            audit(actor, "CRM contact marketing consent changed for account " + account.reference()
                    + " in entity " + entityId);
        }
    }

    @Override
    public List<CrmAddress> addresses(Actor actor, long entityId, long accountId) {
        authorizeRead(actor, entityId);
        requireAccount(entityId, accountId, false);
        return List.copyOf(jdbc.query("SELECT * FROM crm_address WHERE entity_id = ? AND account_id = ? ORDER BY id",
                ADDRESS_MAPPER, entityId, accountId));
    }

    @Override
    @Transactional
    public long createAddress(Actor actor, long entityId, long accountId, AddressType type, String line1,
                              String line2, String city, String region, String postalCode, String countryCode) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        CrmAccount account = requireAccount(entityId, accountId, true);
        AddressValues values = addressValues(type, line1, line2, city, region, postalCode, countryCode);
        jdbc.update("INSERT INTO crm_address (entity_id, account_id, address_type, line1, line2, city, region, "
                        + "postal_code, country_code) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, accountId, values.type().name(), values.line1(), values.line2(), values.city(),
                values.region(), values.postalCode(), values.countryCode());
        long id = jdbc.queryForObject("SELECT MAX(id) FROM crm_address WHERE entity_id = ? AND account_id = ?",
                Long.class, entityId, accountId);
        audit(actor, "CRM " + values.type() + " address created for account " + account.reference()
                + " in entity " + entityId);
        return id;
    }

    @Override
    @Transactional
    public void updateAddress(Actor actor, long entityId, long accountId, long addressId, AddressType type,
                              String line1, String line2, String city, String region, String postalCode,
                              String countryCode) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        CrmAccount account = requireAccount(entityId, accountId, true);
        CrmAddress old = requireAddress(entityId, accountId, addressId);
        AddressValues values = addressValues(type, line1, line2, city, region, postalCode, countryCode);
        if (sameAddress(old, values)) {
            return;
        }
        jdbc.update("INSERT INTO crm_address_history (entity_id, address_id, revision, address_type, line1, line2, "
                        + "city, region, postal_code, country_code, changed_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, addressId, old.revision(), old.type().name(), old.line1(), old.line2(), old.city(),
                old.region(), old.postalCode(), old.countryCode(), actor.id());
        jdbc.update("UPDATE crm_address SET address_type = ?, line1 = ?, line2 = ?, city = ?, region = ?, "
                        + "postal_code = ?, country_code = ?, revision = revision + 1 WHERE entity_id = ? AND account_id = ? AND id = ?",
                values.type().name(), values.line1(), values.line2(), values.city(), values.region(),
                values.postalCode(), values.countryCode(), entityId, accountId, addressId);
        audit(actor, "CRM address revised for account " + account.reference() + " in entity " + entityId);
    }

    @Override
    public List<CrmAddressHistory> addressHistory(Actor actor, long entityId, long accountId, long addressId) {
        authorizeRead(actor, entityId);
        requireAccount(entityId, accountId, false);
        requireAddress(entityId, accountId, addressId);
        return List.copyOf(jdbc.query("SELECT * FROM crm_address_history WHERE entity_id = ? AND address_id = ? "
                        + "ORDER BY revision DESC",
                (rs, row) -> historyRow(rs), entityId, addressId));
    }

    @Override
    public List<CrmAccount> potentialDuplicates(Actor actor, long entityId, long accountId) {
        authorizeRead(actor, entityId);
        CrmAccount source = requireAccount(entityId, accountId, true);
        return List.copyOf(jdbc.query("SELECT * FROM crm_account WHERE entity_id = ? AND id <> ? "
                        + "AND merged_into_account_id IS NULL AND "
                        + "((account_type = ? AND LOWER(name) = LOWER(?)) "
                        + "OR (customer_identifier IS NOT NULL AND customer_identifier = ?) "
                        + "OR (supplier_identifier IS NOT NULL AND supplier_identifier = ?)) "
                        + "ORDER BY LOWER(name), id LIMIT 20",
                ACCOUNT_MAPPER, entityId, accountId, source.type().name(), source.name(),
                source.customerIdentifier(), source.supplierIdentifier()));
    }

    @Override
    @Transactional
    public void mergeAccounts(Actor actor, long entityId, long sourceAccountId, long targetAccountId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        if (sourceAccountId == targetAccountId) {
            throw new IllegalArgumentException("An account cannot be merged into itself.");
        }
        List<CrmAccount> locked = jdbc.query("SELECT * FROM crm_account WHERE entity_id = ? AND id IN (?, ?) "
                        + "ORDER BY id FOR UPDATE",
                ACCOUNT_MAPPER, entityId, sourceAccountId, targetAccountId);
        if (locked.size() != 2) {
            throw new IllegalArgumentException("Source or target account was not found in this entity.");
        }
        CrmAccount source = locked.stream().filter(a -> a.id() == sourceAccountId).findFirst().orElseThrow();
        CrmAccount target = locked.stream().filter(a -> a.id() == targetAccountId).findFirst().orElseThrow();
        if (source.mergedIntoAccountId() != null) {
            if (source.mergedIntoAccountId() == targetAccountId) {
                return;
            }
            throw new IllegalArgumentException("Source account is already merged into another account.");
        }
        if (target.mergedIntoAccountId() != null) {
            throw new IllegalArgumentException("A merged account cannot be a merge target.");
        }

        if (isDescendant(entityId, targetAccountId, sourceAccountId)) {
            jdbc.update("UPDATE crm_account SET parent_account_id = ? WHERE entity_id = ? AND id = ?",
                    source.parentAccountId(), entityId, targetAccountId);
        }
        jdbc.update("UPDATE crm_account SET parent_account_id = ? WHERE entity_id = ? AND parent_account_id = ? AND id <> ?",
                targetAccountId, entityId, sourceAccountId, targetAccountId);
        jdbc.update("UPDATE crm_contact SET account_id = ? WHERE entity_id = ? AND account_id = ?",
                targetAccountId, entityId, sourceAccountId);
        jdbc.update("UPDATE crm_address SET account_id = ? WHERE entity_id = ? AND account_id = ?",
                targetAccountId, entityId, sourceAccountId);
        jdbc.update("UPDATE crm_opportunity SET account_id = ? WHERE entity_id = ? AND account_id = ?",
                targetAccountId, entityId, sourceAccountId);
        jdbc.update("UPDATE crm_activity SET account_id = ? WHERE entity_id = ? AND account_id = ?",
                targetAccountId, entityId, sourceAccountId);
        jdbc.update("UPDATE crm_account_note SET account_id = ? WHERE entity_id = ? AND account_id = ?",
                targetAccountId, entityId, sourceAccountId);
        jdbc.update("INSERT INTO crm_campaign_member "
                        + "(entity_id, campaign_id, account_id, account_reference, account_name, added_at) "
                        + "SELECT source.entity_id, source.campaign_id, ?, source.account_reference, "
                        + "source.account_name, source.added_at FROM crm_campaign_member source "
                        + "WHERE source.entity_id = ? AND source.account_id = ? AND NOT EXISTS ("
                        + "SELECT 1 FROM crm_campaign_member target WHERE target.entity_id = source.entity_id "
                        + "AND target.campaign_id = source.campaign_id AND target.account_id = ?)",
                targetAccountId, entityId, sourceAccountId, targetAccountId);
        jdbc.update("DELETE FROM crm_campaign_member WHERE entity_id = ? AND account_id = ?",
                entityId, sourceAccountId);
        Long sourceTerritoryId = jdbc.queryForObject("SELECT territory_id FROM crm_account "
                        + "WHERE entity_id = ? AND id = ?", Long.class, entityId, sourceAccountId);
        Long targetTerritoryId = jdbc.queryForObject("SELECT territory_id FROM crm_account "
                        + "WHERE entity_id = ? AND id = ?", Long.class, entityId, targetAccountId);
        if (targetTerritoryId == null && sourceTerritoryId != null) {
            jdbc.update("UPDATE crm_account SET territory_id = ? WHERE entity_id = ? AND id = ?",
                    sourceTerritoryId, entityId, targetAccountId);
            int territoryRevision = jdbc.queryForObject("SELECT COALESCE(MAX(revision), 0) + 1 "
                            + "FROM crm_account_territory_history WHERE entity_id = ? AND account_id = ?",
                    Integer.class, entityId, targetAccountId);
            jdbc.update("INSERT INTO crm_account_territory_history "
                            + "(entity_id, account_id, revision, from_territory_id, to_territory_id, changed_by) "
                            + "VALUES (?, ?, ?, NULL, ?, ?)",
                    entityId, targetAccountId, territoryRevision, sourceTerritoryId, actor.id());
        }
        jdbc.update("UPDATE crm_account SET marketing_consent = marketing_consent AND ? "
                        + "WHERE entity_id = ? AND id = ?",
                source.marketingConsent(), entityId, targetAccountId);
        jdbc.update("UPDATE crm_account SET merged_into_account_id = ? WHERE entity_id = ? AND id = ?",
                targetAccountId, entityId, sourceAccountId);
        jdbc.update("INSERT INTO crm_account_merge_history (entity_id, source_account_id, target_account_id, merged_by) "
                        + "VALUES (?, ?, ?, ?)",
                entityId, sourceAccountId, targetAccountId, actor.id());
        audit(actor, "CRM account merged: " + source.reference() + " into " + target.reference()
                + " for entity " + entityId);
    }

    private void authorizeRead(Actor actor, long entityId) {
        if (actor == null) {
            throw new IllegalArgumentException("Actor is required.");
        }
        if (entityId < 1) {
            throw new IllegalArgumentException("Invalid legal entity.");
        }
        platform.legalEntity(actor, entityId);
    }

    private void authorizeWrite(Actor actor, long entityId) {
        if (actor == null) {
            throw new IllegalArgumentException("Actor is required.");
        }
        if (actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may change CRM records.");
        }
        authorizeRead(actor, entityId);
    }

    private void lockEntity(long entityId) {
        jdbc.queryForObject("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE", Long.class, entityId);
    }

    private CrmAccount requireAccount(long entityId, long accountId, boolean unmerged) {
        if (accountId < 1) {
            throw new IllegalArgumentException("Invalid account.");
        }
        CrmAccount account = jdbc.query("SELECT * FROM crm_account WHERE entity_id = ? AND id = ?",
                        ACCOUNT_MAPPER, entityId, accountId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Account not found in this entity."));
        if (unmerged && account.mergedIntoAccountId() != null) {
            throw new IllegalArgumentException("Merged account cannot be changed.");
        }
        return account;
    }

    private CrmContact requireContact(long entityId, long accountId, long contactId) {
        if (contactId < 1) {
            throw new IllegalArgumentException("Invalid contact.");
        }
        return jdbc.query("SELECT * FROM crm_contact WHERE entity_id = ? AND account_id = ? AND id = ?",
                        CONTACT_MAPPER, entityId, accountId, contactId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Contact not found in this account."));
    }

    private CrmAddress requireAddress(long entityId, long accountId, long addressId) {
        if (addressId < 1) {
            throw new IllegalArgumentException("Invalid address.");
        }
        return jdbc.query("SELECT * FROM crm_address WHERE entity_id = ? AND account_id = ? AND id = ?",
                        ADDRESS_MAPPER, entityId, accountId, addressId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Address not found in this account."));
    }

    private boolean isDescendant(long entityId, long possibleDescendant, long accountId) {
        Long parentId = jdbc.queryForObject("SELECT parent_account_id FROM crm_account WHERE entity_id = ? AND id = ?",
                Long.class, entityId, possibleDescendant);
        List<Long> visited = new ArrayList<>();
        while (parentId != null) {
            if (parentId == accountId) {
                return true;
            }
            if (visited.contains(parentId)) {
                throw new IllegalStateException("Stored CRM hierarchy contains a cycle.");
            }
            visited.add(parentId);
            parentId = jdbc.queryForObject("SELECT parent_account_id FROM crm_account WHERE entity_id = ? AND id = ?",
                    Long.class, entityId, parentId);
        }
        return false;
    }

    private void audit(Actor actor, String description) {
        platform.recordAuditEvent(actor, description);
    }

    private static boolean creditTransitionAllowed(CreditStatus from, CreditStatus to) {
        return switch (from) {
            case UNASSESSED -> true;
            case APPROVED -> to == CreditStatus.ON_HOLD || to == CreditStatus.REJECTED;
            case ON_HOLD -> to == CreditStatus.APPROVED || to == CreditStatus.REJECTED;
            case REJECTED -> false;
        };
    }

    private static boolean sameAddress(CrmAddress old, AddressValues values) {
        return old.type() == values.type() && old.line1().equals(values.line1()) && old.line2().equals(values.line2())
                && old.city().equals(values.city()) && old.region().equals(values.region())
                && old.postalCode().equals(values.postalCode()) && old.countryCode().equals(values.countryCode());
    }

    private static void validatePage(int page, int size) {
        if (page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Invalid CRM page or page size.");
        }
    }

    private static String normalizeReference(String value, String label) {
        if (value == null) {
            throw new IllegalArgumentException("Invalid " + label + ".");
        }
        String normalized = value.strip();
        if (!REFERENCE.matcher(normalized).matches()) {
            throw new IllegalArgumentException("Invalid " + label + ".");
        }
        return normalized;
    }

    private static String optionalIdentifier(String value, String label) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.strip();
        if (!IDENTIFIER.matcher(normalized).matches()) {
            throw new IllegalArgumentException("Invalid " + label + ".");
        }
        return normalized;
    }

    private static String requiredText(String value, int maxLength, String label) {
        if (value == null) {
            throw new IllegalArgumentException("Invalid " + label + ".");
        }
        String normalized = value.strip();
        if (normalized.isEmpty() || normalized.length() > maxLength) {
            throw new IllegalArgumentException("Invalid " + label + ".");
        }
        return normalized;
    }

    private static String optionalText(String value, int maxLength, String label) {
        String normalized = value == null ? "" : value.strip();
        if (normalized.length() > maxLength) {
            throw new IllegalArgumentException("Invalid " + label + ".");
        }
        return normalized;
    }

    private static ContactValues contactValues(String name, String title, String email, String phone) {
        String normalizedEmail = optionalText(email, 254, "contact email");
        if (!normalizedEmail.isEmpty() && !EMAIL.matcher(normalizedEmail).matches()) {
            throw new IllegalArgumentException("Invalid contact email.");
        }
        return new ContactValues(requiredText(name, 120, "contact name"),
                optionalText(title, 80, "contact title"), normalizedEmail,
                optionalText(phone, 40, "contact phone"));
    }

    private static AddressValues addressValues(AddressType type, String line1, String line2, String city,
                                               String region, String postalCode, String countryCode) {
        if (type == null) {
            throw new IllegalArgumentException("Address type is required.");
        }
        String country = countryCode == null ? "" : countryCode.strip();
        if (!COUNTRY.matcher(country).matches()) {
            throw new IllegalArgumentException("Country code must be two uppercase letters.");
        }
        return new AddressValues(type, requiredText(line1, 120, "address line"),
                optionalText(line2, 120, "address line"), requiredText(city, 80, "city"),
                optionalText(region, 80, "region"), requiredText(postalCode, 20, "postal code"), country);
    }

    private static CrmAccount accountRow(ResultSet rs, int row) throws SQLException {
        return new CrmAccount(rs.getLong("id"), rs.getLong("entity_id"), rs.getString("reference"),
                rs.getString("name"), AccountType.valueOf(rs.getString("account_type")),
                rs.getObject("parent_account_id", Long.class), rs.getString("customer_identifier"),
                rs.getString("supplier_identifier"), CreditStatus.valueOf(rs.getString("credit_status")),
                rs.getBoolean("marketing_consent"), rs.getObject("merged_into_account_id", Long.class));
    }

    private static CrmAddressHistory historyRow(ResultSet rs) throws SQLException {
        return new CrmAddressHistory(rs.getLong("address_id"), rs.getInt("revision"),
                AddressType.valueOf(rs.getString("address_type")), rs.getString("line1"), rs.getString("line2"),
                rs.getString("city"), rs.getString("region"), rs.getString("postal_code"),
                rs.getString("country_code"), rs.getString("changed_by"), rs.getTimestamp("changed_at").toInstant());
    }

    private record ContactValues(String name, String title, String email, String phone) {}

    private record AddressValues(AddressType type, String line1, String line2, String city,
                                 String region, String postalCode, String countryCode) {}
}
