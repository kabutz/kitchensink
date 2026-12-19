// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.kitchensink.erp.catalog.api.*;
import org.kitchensink.erp.crm.api.*;
import org.kitchensink.erp.demodata.api.DemoProfile;
import org.kitchensink.erp.demodata.api.DemoScenario;
import org.kitchensink.erp.demodata.api.DemoTargets;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.*;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.*;
import org.kitchensink.erp.procurement.api.*;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.kitchensink.erp.quotations.api.*;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.workforce.api.WorkforceService;

/**
 * Master data and the 26 guided scenarios of one demo company, created through the owning modules' public
 * operations only. One instance per company; the three instances are consecutive parts of every load.
 */
public class MasterDataPart implements DemoPart {
    private static final String[] CODES = {"DEMO-MFG", "DEMO-WHOLESALE", "DEMO-RETAIL"};
    private static final String[] NAMES = {"Everything But the Kitchen Sink Ltd — Manufacturing",
            "Everything But the Kitchen Sink Ltd — Wholesale", "Everything But the Kitchen Sink Ltd — Retail"};
    private static final String[] CURRENCIES = {"EUR", "GBP", "USD"};

    private final int index;
    private final PlatformService platform;
    private final CrmService crm;
    private final CatalogService catalog;
    private final PricingService pricing;
    private final InventoryService inventory;
    private final ProcurementService procurement;
    private final QuotationService quotations;
    private final SalesService sales;
    private final ProjectsService projects;
    private final WorkforceService workforce;

    /**
     * Creates the part for one company.
     * @param index zero-based company index: 0 manufacturing, 1 wholesale, 2 retail
     * @param platform entities, locations and personas
     * @param crm accounts, contacts and addresses
     * @param catalog products and publications
     * @param pricing price books and tax
     * @param inventory warehouses, stock and transfers
     * @param procurement supplier catalog and purchase orders
     * @param quotations quotations
     * @param sales sales orders
     * @param projects projects and tasks
     * @param workforce teams and employees
     */
    public MasterDataPart(int index, PlatformService platform, CrmService crm, CatalogService catalog,
                          PricingService pricing, InventoryService inventory, ProcurementService procurement,
                          QuotationService quotations, SalesService sales, ProjectsService projects,
                          WorkforceService workforce) {
        this.index = index;
        this.platform = platform; this.crm = crm; this.catalog = catalog; this.pricing = pricing;
        this.inventory = inventory; this.procurement = procurement; this.quotations = quotations;
        this.sales = sales; this.projects = projects; this.workforce = workforce;
    }

    /** {@inheritDoc} */
    @Override
    public String key() {
        return "MASTER-" + CODES[index];
    }

    /** {@inheritDoc} */
    @Override
    public String title() {
        return "Master data and scenarios for " + CODES[index];
    }

    /** {@inheritDoc} */
    @Override
    public DemoCounts load(DemoLoadContext context) {
        Actor actor = context.actor();
        LocalDate minimumQuoteValidity = LocalDate.now(context.clock()).plusDays(30);
        return populateEntity(actor, demoApprover(actor), index, context.profile().targets(),
                context.profile() == DemoProfile.SMALL, context.endDate(), minimumQuoteValidity,
                context.scenarioSink());
    }

    /** Creates correlated master records and physical-only examples in this part's company. */
    private DemoCounts populateEntity(Actor actor, Actor procurementApprover, int index, DemoTargets targets,
                                      boolean small, LocalDate date, LocalDate minimumQuoteValidity,
                                      Consumer<DemoScenario> scenarios) {
        int productCount = DemoTargets.share(targets.products(), index);
        int spareEnd = productCount * 67 / 400;
        int assemblyEnd = productCount * 84 / 400;
        int sampleAssembly = productCount * 70 / 400;
                                platform.createLegalEntity(actor, CODES[index], NAMES[index], CURRENCIES[index]);
        long entity = platform.legalEntities(actor).stream().filter(e -> e.code().equals(CODES[index]))
                .findFirst().orElseThrow().id();
        long operationsTeam = workforce.createTeam(actor, entity, "DEMO-TEAM-OPERATIONS",
                "Fictional Kitchen Operations");
        int employeeCount = DemoTargets.share(targets.employees(), index);
        for (int n = 0; n < employeeCount; n++) {
            String employeeSuffix = String.format(java.util.Locale.ROOT, "%05d", n + 1);
            workforce.createEmployee(actor, entity, operationsTeam, "DEMO-EMP-" + employeeSuffix,
                    "Fictional employee " + employeeSuffix,
                    BigDecimal.valueOf(18L + n % 7).setScale(4), 25);
        }
        if (catalog.searchUnits(actor, entity, "EA", 0, 100).entries().stream().noneMatch(u -> u.code().equals("EA"))) {
            catalog.createUnit(actor, entity, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        catalog.createFamily(actor, entity, "DEMO-KITCHEN", "Kitchen fixtures and repair parts");
        catalog.createCategory(actor, entity, "DEMO-SPARES", "Replacement valves, seals and fittings", null);
        catalog.createCategory(actor, entity, "DEMO-ASSEMBLIES", "Manufactured sink assemblies", null);
        catalog.createCategory(actor, entity, "DEMO-FIXTURES", "Sinks, taps and accessories", null);
        List<Long> skus = new ArrayList<>();
        String[] products = {"Brushed steel sink", "Mixer tap", "Drain assembly", "Valve cartridge", "Silicone seal kit",
                "Waste trap", "Mounting bracket", "Flexible connector", "Ceramic basin", "Filter housing"};
        pricing.createTaxCategory(actor, entity, "DEMO-STANDARD", "Illustrative standard tax");
        pricing.createTaxRule(actor, entity, "DEMO-STANDARD", new BigDecimal("20"), false, date.minusYears(2), date.plusYears(5));
        pricing.setShippingRule(actor, entity, PricingChannel.WHOLESALE, "GB", CURRENCIES[index],
                BigDecimal.ZERO, BigDecimal.ZERO, null, "DEMO-STANDARD");
        long book = pricing.createPriceBook(actor, entity, "DEMO-TRADE", "Fictional trade prices",
                PricingChannel.WHOLESALE, CURRENCIES[index], null, BigDecimal.ZERO);
        long retailBook = pricing.createPriceBook(actor, entity, "DEMO-RETAIL", "Fictional showroom prices",
                PricingChannel.B2C, CURRENCIES[index], null, BigDecimal.ZERO);
        long publication = catalog.createPublication(actor, entity, "DEMO-SHOP", "Fictional kitchen shop", CatalogChannel.B2C);
        for (int n = 0; n < productCount; n++) {
            String category = n < spareEnd ? "DEMO-SPARES" : n < assemblyEnd ? "DEMO-ASSEMBLIES" : "DEMO-FIXTURES";
            TrackingPolicy tracking = n == 1 ? TrackingPolicy.LOT : n == 2 ? TrackingPolicy.SERIAL : TrackingPolicy.BULK;
            long sku = catalog.createProduct(actor, entity, "DEMO-SKU-" + String.format(java.util.Locale.ROOT, "%05d", n + 1),
                    products[n % products.length] + " — model " + (n + 1), "DEMO-KITCHEN", category,
                    "EA", tracking, null, null, null, null, null, Map.of());
            boolean channelSku = n < 400 || n == spareEnd || n == assemblyEnd;
            if (channelSku) {
                catalog.changeLifecycle(actor, entity, sku, CatalogLifecycle.ACTIVE);
                pricing.setBookItem(actor, entity, book, sku, BigDecimal.valueOf(25L + n % 175), "DEMO-STANDARD");
                pricing.setBookItem(actor, entity, retailBook, sku, BigDecimal.valueOf(35L + n % 175), "DEMO-STANDARD");
                catalog.includeSku(actor, entity, publication, sku);
            }
            skus.add(sku);
        }
        pricing.changePriceBookStatus(actor, entity, book, PricingStatus.ACTIVE);
        pricing.changePriceBookStatus(actor, entity, retailBook, PricingStatus.ACTIVE);
        catalog.changePublicationStatus(actor, entity, publication, PublicationStatus.ACTIVE);
        int customers = DemoTargets.share(targets.customers(), index);
        int customersWithDetails = small ? customers : Math.min(100, customers);
        int projectCount = DemoTargets.share(targets.projects(), index);
        List<Long> projectCustomers = new ArrayList<>(projectCount);
        long firstCustomer = 0;
        for (int n = 0; n < customers; n++) {
            long account = crm.createAccount(actor, entity, "DEMO-CUST-" + (n + 1),
                    "Fictional " + new String[]{"Copperbrook", "Willowhaven", "Alderquay", "Cobalt Vale"}[n % 4]
                            + " Kitchens " + (n + 1), AccountType.ORGANIZATION, null, "DEMO-C-" + (n + 1), null);
            if (n == 0) firstCustomer = account;
            if (projectCustomers.size() < projectCount) projectCustomers.add(account);
            if (n < customersWithDetails) {
                crm.createContact(actor, entity, account, "Demo buyer " + (n + 1), "Fictional purchasing contact",
                        "buyer" + (n + 1) + "@example.invalid", "", false);
                crm.createAddress(actor, entity, account, AddressType.SHIPPING, (n + 1) + " Example Lane", "",
                        "Fictional Harbour", "", "DEMO1", "GB");
            }
        }
        LocalDate quoteValidity = date.plusDays(30);
        if (quoteValidity.isBefore(minimumQuoteValidity)) quoteValidity = minimumQuoteValidity;
        long quote = quotations.createQuote(actor, entity, "DEMO-QUOTE-001", firstCustomer, quoteValidity, book,
                "GB", "STANDARD", List.of(new QuotationLineRequest("STANDARD", "Standard sink", skus.get(0),
                        new BigDecimal("2"), "EA", false, 14, new BigDecimal("12.50"))));
        long reviewQuote = quotations.createQuote(actor, entity, "DEMO-QUOTE-REVIEW-001", firstCustomer,
                quoteValidity, book, "GB", "STANDARD", List.of(new QuotationLineRequest("STANDARD",
                        "Sink awaiting trade review", skus.get(0), BigDecimal.ONE, "EA", false, 14,
                        new BigDecimal("12.50"))));
        quotations.submitRevision(actor, entity, reviewQuote, 1);
        long salesOrder = sales.createOrder(actor, entity, "DEMO-SO-001", firstCustomer, book, date, "GB",
                List.of(new SalesOrderLineRequest(skus.get(0), BigDecimal.ONE, null, null)));
        long creditReviewOrder = sales.createOrder(actor, entity, "DEMO-SO-CREDIT-001", firstCustomer, book,
                date, "GB", List.of(new SalesOrderLineRequest(skus.get(0), BigDecimal.ONE, null, null)));
        sales.submitOrder(actor, entity, creditReviewOrder);
        long scenarioProject = 0;
        for (int n = 0; n < projectCount; n++) {
            String projectSuffix = String.format(java.util.Locale.ROOT, "%03d", n + 1);
            LocalDate projectStart = date.plusDays(n % 30);
            long project = projects.createProject(actor, entity, "DEMO-PROJECT-" + projectSuffix,
                    "Fictional kitchen showroom planning " + (n + 1), projectCustomers.get(n), projectStart,
                    projectStart.plusDays(60), new BigDecimal("1500.00"), "DEMO-PROJECT-SEED-" + projectSuffix);
            if (n == 0) scenarioProject = project;
            projects.addTask(actor, entity, project, "DEMO-PROJECT-TASK-" + projectSuffix + "-01",
                    "Confirm showroom measurements", null, projectStart.plusDays(1), projectStart.plusDays(7),
                    new BigDecimal("8.00"));
            projects.addTask(actor, entity, project, "DEMO-PROJECT-TASK-" + projectSuffix + "-02",
                    "Prepare sink layout and fixture selection", null, projectStart.plusDays(8),
                    projectStart.plusDays(14), new BigDecimal("6.00"));
        }
        long supplier = 0;
        int supplierCount = DemoTargets.share(targets.suppliers(), index);
        for (int n = 0; n < supplierCount; n++) {
            long account = crm.createAccount(actor, entity, "DEMO-SUP-" + (n + 1),
                    "Fictional Foundry Supply " + (n + 1), AccountType.ORGANIZATION, null, null, "DEMO-S-" + (n + 1));
            if (n == 0) supplier = account;
            if (n < 20) {
                crm.createContact(actor, entity, account, "Demo supplier desk " + (n + 1), "Order desk",
                        "supplier" + (n + 1) + "@example.invalid", "", false);
            }
        }
        for (int n = 0; n < (index < 2 ? 2 : 0); n++) {
            platform.createLocation(actor, entity, "DEMO-STORE-" + (n + 1), "Fictional kitchen showroom " + (n + 1));
        }
        long main = inventory.createWarehouse(actor, entity, "DEMO-MAIN", "Main distribution warehouse", null);
        long branch = inventory.createWarehouse(actor, entity, "DEMO-BRANCH", "Regional replenishment warehouse", null);
        long bin = inventory.createBin(actor, entity, main, "DEMO-RACK", "Receiving and picking rack");
        long other = inventory.createBin(actor, entity, branch, "DEMO-RACK", "Branch receiving rack");
        for (int n = 0; n < 20; n++) {
            List<String> serials = n == 2 ? List.of("DEMO-SERIAL-001", "DEMO-SERIAL-002") : List.of();
            long receipt = inventory.createReceipt(actor, entity, "DEMO-OPEN-" + (n + 1), bin,
                    date.minusDays(30), "Fictional opening stock — physical only, pending accounting",
                    List.of(new StockItemRequest(skus.get(n), BigDecimal.valueOf(n == 2 ? 2 : 20), "EA",
                            BigDecimal.valueOf(10L + n), n == 1 ? "DEMO-LOT-001" : null,
                            n == 1 ? date.plusDays(90) : null, serials, "Opening fixture")));
            inventory.postReceipt(actor, entity, receipt);
        }
        long reservation = inventory.reserve(actor, entity, "DEMO-RESERVED", skus.get(0),
                BigDecimal.valueOf(5), "EA", date, null, null);
        long transfer = inventory.createTransfer(actor, entity, "DEMO-IN-TRANSIT", bin, other, date,
                "Fictional branch replenishment", List.of(new StockItemRequest(skus.get(3),
                        BigDecimal.valueOf(4), "EA", BigDecimal.ZERO, null, null, List.of(), "Transfer fixture")));
        inventory.dispatchTransfer(actor, entity, transfer);
        inventory.issue(actor, entity, "DEMO-PARTIAL-FIFO", bin, date, "Physical-only demonstration issue",
                List.of(new StockItemRequest(skus.get(4), BigDecimal.valueOf(3), "EA", BigDecimal.ZERO,
                        null, null, List.of(), "Pending accounting")));
        inventory.setReorderPoint(actor, entity, bin, skus.get(20), BigDecimal.TEN);
        long count = inventory.createCount(actor, entity, "DEMO-COUNT-OPEN", bin, date);
        procurement.configure(actor, entity, new BigDecimal("10000"), BigDecimal.ZERO);
        procurement.setSupplierCatalogItem(actor, entity, supplier, skus.get(0), "DEMO-SUP-SINK", "EA",
                new BigDecimal("40"), CURRENCIES[index], 7);
        long po = procurement.createPurchaseOrder(actor, entity, "DEMO-PO-PARTIAL", supplier, CURRENCIES[index],
                date.minusDays(15), List.of(new PurchaseOrderLineRequest(skus.get(0), BigDecimal.TEN, "EA",
                        new BigDecimal("40"), "Fictional replenishment — purchasing only")));
        procurement.submitPurchaseOrder(actor, entity, po);
        if ("SUBMITTED".equals(procurement.purchaseOrder(actor, entity, po).status())) {
            procurement.approvePurchaseOrder(procurementApprover, entity, po, "Demo approval");
        }
        procurement.acknowledgePurchaseOrder(actor, entity, po, "DEMO-ACK-001", date.minusDays(14));
        procurement.recordReceipt(actor, entity, po, "DEMO-DELIVERY-001", "DEMO-PURCHASE-RECEIPT",
                date.minusDays(10), List.of(new PurchaseReceiptLineRequest(1, new BigDecimal("4"), "EA", null, null)));
        if (index == 0) {
            scenario(scenarios, entity, "Reserved sink demand", "20 on hand, 5 reserved, 15 available; no journal.", "/inventory/reservations/" + reservation);
            scenario(scenarios, entity, "Branch goods in transit", "Four valve cartridges dispatched; destination not on hand.", "/inventory/transfers/" + transfer);
            scenario(scenarios, entity, "Open cycle count", "Opening stock snapshot captured; count is not posted.", "/inventory/counts/" + count);
            scenario(scenarios, entity, "Partial supplier delivery", "10 ordered, 4 received, 6 outstanding; purchasing only, no stock/journal coupling.", "/procurement/orders/" + po);
            scenario(scenarios, entity, "Customer quotation draft", "DEMO-QUOTE-001 is a DRAFT for two sinks; gross 60.00 in this entity currency. No order, reservation, or posting.", "/quotations/" + quote);
            scenario(scenarios, entity, "Customer quotation awaiting review", "DEMO-QUOTE-REVIEW-001 is SUBMITTED for administrator review; no order, reservation, or posting.", "/quotations/" + reviewQuote);
            scenario(scenarios, entity, "Customer sales-order draft", "DEMO-SO-001 is a priced one-sink DRAFT; it is not submitted, reserved, fulfilled, invoiced, or posted.", "/sales/orders/" + salesOrder);
            scenario(scenarios, entity, "Sales order awaiting credit review", "DEMO-SO-CREDIT-001 is ON_HOLD because CRM credit is UNASSESSED; it has no reservation or posting.", "/sales/orders/" + creditReviewOrder);
            scenario(scenarios, entity, "Customer showroom planning project", "DEMO-PROJECT-001 is ACTIVE with two PLANNED tasks and a 1,500.00 functional-currency budget ceiling; no work, billing, cost, invoice, or journal is recorded.", "/projects/" + scenarioProject);
            scenario(scenarios, entity, "Fictional employee directory", employeeCount
                    + " active fictional employees belong to DEMO-TEAM-OPERATIONS; no timesheets or payroll runs are recorded.",
                    "/workforce");
            scenario(scenarios, entity, "Serial genealogy", "Two available serials DEMO-SERIAL-001/002.", "/inventory/serials?text=DEMO-SERIAL");
            scenario(scenarios, entity, "Dated lot selection", "DEMO-LOT-001 expires 90 days after the fixed reference date.", "/inventory/lots?text=DEMO-LOT");
            scenario(scenarios, entity, "Partial FIFO consumption", "Seal kit: 17 remaining at 14 each, value 238.00; physical only.", "/inventory/movements?text=DEMO-PARTIAL-FIFO");
            scenario(scenarios, entity, "Never-stocked reorder shortage", "SKU 21 has zero on hand against threshold 10.", "/inventory?text=DEMO-SKU-00021");
            scenario(scenarios, entity, "Online kitchen shop", "Active B2C catalog with real products and retail prices; checkout is simulated.", "/storefront");
            scenario(scenarios, entity, "Trade and showroom price comparison", "Two active price books; illustrative 20% tax, no accounting entries.", "/pricing");
            scenario(scenarios, entity, "Fictional customer contacts", "Customer organizations have shipping addresses and example.invalid buyer emails.", "/crm/accounts?text=DEMO-CUST");
            scenario(scenarios, entity, "Supplier sourcing catalog", "First supplier offers sink SKU 1 at 40 each with a seven-day lead time.", "/procurement");
            scenario(scenarios, entity, "Spare parts master", "Replacement parts are categorized independently from manufactured assemblies.", "/catalog?text=DEMO-SKU-00001");
            scenario(scenarios, entity, "Manufactured assembly master", "Assembly SKUs exist; no fabricated BOM or production order.", "/catalog/sku/" + skus.get(sampleAssembly));
            scenario(scenarios, entity, "Serial product master", "Serial policy is explicit on SKU 3, independent of physical serial history.", "/catalog/sku/" + skus.get(2));
            scenario(scenarios, entity, "Physical FIFO valuation", "On-hand layer value 7490.00 in this entity currency; 52.00 remains in transit. No journal reconciliation claim.", "/inventory/valuation");
            scenario(scenarios, entity, "Opening receipt audit", "Twenty historical receipts remain immutable, each with a real source document.", "/inventory/movements?text=DEMO-OPEN");
            scenario(scenarios, entity, "Fictional showroom locations", "Two platform locations represent this entity's showrooms.", "/locations/search");
            scenario(scenarios, entity, "Regional warehouse arrival", "Branch has four in-transit units awaiting the real transfer receipt action.", "/inventory");
            scenario(scenarios, entity, "Unstocked online product", "Published SKU 21 has a reorder shortage; catalog publication does not invent availability.", "/catalog/sku/" + skus.get(20));
        }
        return new DemoCounts(1, productCount, customers, supplierCount, 2, index < 2 ? 2 : 0, 22, 1, 0);
    }

    private Actor demoApprover(Actor actor) {
        String id = "demo-procurement-approver";
        try {
            Actor approver = platform.localActor(id);
            if (approver.role() != Actor.Role.ADMIN) {
                throw new IllegalStateException("The demo procurement approver must be an administrator.");
            }
            return approver;
        } catch (IllegalArgumentException ex) {
            platform.createLocalPersona(actor, id, "Demo procurement approver", Actor.Role.ADMIN);
            return platform.localActor(id);
        }
    }

    /** Adds a guided scenario referencing a real entity-owned record; the engine numbers it. */
    private static void scenario(Consumer<DemoScenario> scenarios, long entity, String title, String expected,
                                 String path) {
        scenarios.accept(new DemoScenario(0, entity, title, expected, path));
    }
}
