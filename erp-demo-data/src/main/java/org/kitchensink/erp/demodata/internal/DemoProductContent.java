// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Product content of the three demo companies: categories, units, names, descriptions and trade prices that suit each
 * product (REQ-0002-R6, R8). Pure data and deterministic selection; it creates nothing and calls no module.
 * Company 0 is the manufacturer, 1 the wholesaler and 2 the online retailer.
 */
final class DemoProductContent {
    /** Products that use a unit other than {@code EA} start after this many fixed, stocked products. */
    static final int EACH_ONLY_PREFIX = 21;
    /** Number of fixed leading products the guided scenarios refer to (sink, tap, drain, valve cartridge, seal kit). */
    static final int CORE_PRODUCTS = 5;

    /** A catalog category of one company. */
    record Category(String code, String name) {}

    /** A unit of measure; {@code factor} expresses one unit in the dimension's base unit. */
    record Unit(String code, String name, String dimension, BigDecimal factor) {}

    /** One product: {@code category} indexes {@link #categories(int)}; the price is the trade price. */
    record Product(String name, String description, int category, String unit, BigDecimal tradePrice) {}

    /** Item template: name with one %s for the variant, description, unit and base price. */
    private record Item(String name, String description, String unit, String price) {
        static Item of(String text) {
            String[] f = text.split("\\|");
            return new Item(f[0], f[1], f[2], f[3]);
        }
    }

    private record CategoryContent(Category category, List<Item> items, List<String> variants) {
        static CategoryContent of(String code, String name, String variants, String... items) {
            return new CategoryContent(new Category(code, name), java.util.Arrays.stream(items).map(Item::of).toList(),
                    List.of(variants.split(",")));
        }
    }

    static final List<Unit> UNITS = List.of(new Unit("EA", "Each", "COUNT", BigDecimal.ONE),
            new Unit("PK", "Pack of 10", "COUNT", BigDecimal.TEN), new Unit("M", "Metre", "LENGTH", BigDecimal.ONE),
            new Unit("KG", "Kilogram", "MASS", BigDecimal.ONE), new Unit("L", "Litre", "VOLUME", BigDecimal.ONE));

    private static final List<List<CategoryContent>> COMPANIES = List.of(
            List.of(
                CategoryContent.of("DEMO-FIXTURES", "Sinks and taps",
                        "Brushed Steel,Polished Steel,Matt Black,Brushed Brass,Chrome,Satin Nickel",
                        "%s Single-Bowl Kitchen Sink|Single bowl with drainer, pressed from 1.2 mm stainless steel; waste fitting included.|EA|189",
                        "%s Single-Lever Mixer Tap|Swivel spout and 35 mm ceramic-disc cartridge for mains pressure.|EA|119",
                        "%s Double-Bowl Kitchen Sink|Two equal bowls for inset or undermount fitting, 18/10 stainless steel.|EA|259",
                        "%s Pull-Out Spray Tap|Single-lever tap with pull-out spray head and a 1.5 m hose.|EA|169"),
                CategoryContent.of("DEMO-ASSEMBLIES", "Manufactured sink assemblies", "600 mm,800 mm,1000 mm,1200 mm,1500 mm",
                        "Sink and Drainer Assembly, %s|Welded sink with drainer, tap hole punched and waste fitted, ready to install.|EA|329",
                        "Drain Assembly, %s|Strainer waste, overflow and trap, pre-assembled and leak-tested.|EA|39",
                        "Sink Unit with Cabinet, %s|Sink assembly on a base cabinet with soft-close doors.|EA|449",
                        "Utility Trough Assembly, %s|Heavy-duty trough with wall brackets for workshops and laundries.|EA|279"),
                CategoryContent.of("DEMO-SPARES", "Replacement valves, seals and fittings", "Standard,Heavy Duty,Food Grade,Long Life,Economy",
                        "Valve Cartridge, %s|Replacement 35 mm ceramic-disc cartridge for single-lever taps.|EA|13",
                        "Silicone Seal Kit, %s|Washers and O-rings for taps and wastes in a resealable bag.|EA|14",
                        "Flexible Connector, %s|Braided hose with 15 mm compression ends, 500 mm.|EA|9",
                        "Waste Trap, %s|40 mm plastic bottle trap with outlet adaptor.|EA|12"),
                CategoryContent.of("DEMO-COMPONENTS", "Purchased components", "Grade A,Grade B,Type 1,Type 2,Type 3",
                        "Mounting Bracket, %s|Zinc-plated steel bracket for wall and cabinet fixing.|EA|4",
                        "Pressed Bowl Blank, %s|Deep-drawn stainless steel bowl, unpolished, for further assembly.|EA|46",
                        "Brass Tap Body, %s|Forged and machined body for single-lever taps, unplated.|EA|21",
                        "Cartridge Housing, %s|Machined housing for 35 mm ceramic cartridges.|PK|38"),
                CategoryContent.of("DEMO-MATERIALS", "Raw materials", "304,316,Annealed,Cold Rolled,Polished",
                        "Stainless Steel Sheet 1.2 mm, %s|Sheet for pressing and welding sink bowls.|KG|4",
                        "Copper Tube 15 mm, %s|Drawn copper tube for pipework and tap tails.|M|6",
                        "Brass Rod 20 mm, %s|Free-cutting brass bar for turning tap bodies.|KG|9",
                        "Polishing Compound, %s|Buffing compound for finishing steel and brass.|KG|11",
                        "Welding Wire Spool, %s|Filler wire for welding sink bowls and seams.|EA|34"),
                CategoryContent.of("DEMO-ACCESSORIES", "Accessories and care", "Small,Medium,Large,Universal,Premium",
                        "Sink Grid, %s|Stainless steel bowl protector grid.|EA|19",
                        "Chopping Board Insert, %s|Hardwood board that rests on the sink rim.|EA|27",
                        "Steel Cleaner, %s|Non-abrasive cleaner for stainless steel surfaces.|L|8",
                        "Colander Insert, %s|Fold-flat colander that sits across the bowl.|EA|22")),
            List.of(
                CategoryContent.of("DEMO-COMM-SINKS", "Commercial sinks", "600 mm,900 mm,1200 mm,1500 mm,1800 mm,2100 mm",
                        "Single-Bowl Catering Sink, %s|Heavy-gauge stainless steel, upstand and tap holes for commercial kitchens.|EA|395",
                        "Pot Wash Sink with Drainer, %s|Deep bowl and drainer for washing pots, with rear splashback.|EA|620",
                        "Double-Bowl Prep Sink, %s|Two bowls with centre drainer for food preparation areas.|EA|540",
                        "Hand Wash Basin, %s|Wall-mounted basin with knee-operated taps for hygiene stations.|EA|210"),
                CategoryContent.of("DEMO-COMM-TAPS", "Commercial taps", "Chrome,Brushed Steel,Lever Operated,Sensor Operated,Wall Mounted",
                        "Mixer Tap, %s|Single-lever mixer with swivel spout for commercial sinks.|EA|98",
                        "Pre-Rinse Spray Tap, %s|Long-reach spray arm for rinsing crockery before washing.|EA|245",
                        "Pillar Tap Pair, %s|Hot and cold pillar taps with quarter-turn valves.|EA|64",
                        "Hand Wash Tap, %s|Short-reach tap with thermostatic mixing for hand basins.|EA|132"),
                CategoryContent.of("DEMO-WASTE", "Waste and drainage", "40 mm,50 mm,70 mm,100 mm,Heavy Duty",
                        "Basket Strainer Waste, %s|Stainless steel waste with removable basket and plug.|EA|24",
                        "Grease Trap, %s|Under-sink trap that separates fat before it enters the drain.|EA|185",
                        "Bottle Trap, %s|Plastic trap with swivel outlet and cleaning access.|EA|11",
                        "Floor Gully, %s|Stainless steel floor drain for wash-down areas.|EA|76"),
                CategoryContent.of("DEMO-PIPEWORK", "Pipework and fittings", "15 mm,22 mm,28 mm,Brass,Plastic",
                        "Copper Pipe, %s|Straight lengths of drawn copper tube.|M|7",
                        "Compression Fitting Pack, %s|Ten assorted couplers and elbows.|PK|31",
                        "Isolating Valve, %s|Quarter-turn isolation valve for supply pipes.|EA|8",
                        "Flexible Tap Connector, %s|Braided stainless steel hose with fitted washers.|EA|6"),
                CategoryContent.of("DEMO-CATERING", "Catering equipment", "Small,Medium,Large,Heavy Duty,Standard",
                        "Gastronorm Pan, %s|Stainless steel pan that fits standard counters and ovens.|EA|22",
                        "Wall Shelf, %s|Stainless steel shelf with brackets for kitchens and pantries.|EA|58",
                        "Prep Table, %s|Stainless steel worktop with undershelf.|EA|285",
                        "Colander and Strainer Set, %s|Perforated strainers for draining pasta and vegetables.|EA|34"),
                CategoryContent.of("DEMO-HYGIENE", "Cleaning and hygiene", "5 L,10 L,20 L,Pack of 6,Pack of 12",
                        "Degreaser, %s|Concentrated degreaser for kitchen surfaces.|L|4",
                        "Descaler, %s|Removes limescale from taps and sinks.|L|5",
                        "Sanitiser Spray, %s|Food-safe surface sanitiser, ready to use.|EA|6",
                        "Microfibre Cloths, %s|Colour-coded cloths for hygiene zones.|PK|9")),
            List.of(
                CategoryContent.of("DEMO-KITCHEN-SINKS", "Kitchen sinks", "White Ceramic,Brushed Steel,Black Granite,Grey Granite,Cream Ceramic,Copper",
                        "%s Single-Bowl Kitchen Sink|One generous bowl with a reversible drainer and waste included.|EA|229",
                        "%s Farmhouse Sink|Deep apron-front sink for traditional kitchens.|EA|389",
                        "%s Undermount Sink|Fits flush beneath stone and solid-surface worktops.|EA|299",
                        "%s Bar Sink|Compact round bowl for island and bar areas.|EA|119"),
                CategoryContent.of("DEMO-FAUCETS", "Faucets", "Chrome,Brushed Nickel,Matte Black,Brushed Gold,Stainless Steel,Bronze",
                        "%s Single-Handle Faucet|High-arc spout and a ceramic cartridge that is easy to replace.|EA|89",
                        "%s Pull-Down Faucet|Pull-down spray head with two spray settings.|EA|149",
                        "%s Bridge Faucet|Two handles with a decorative bridge for classic kitchens.|EA|199",
                        "%s Touchless Faucet|Motion sensor starts and stops the water flow.|EA|219"),
                CategoryContent.of("DEMO-DRAINS", "Drains and disposers", "1.5 inch,2 inch,Stainless,Matte Black,Chrome",
                        "Basket Strainer Drain, %s|Drain with removable basket and a plug that seals.|EA|19",
                        "Food Waste Disposer, %s|Continuous-feed disposer with sound insulation.|EA|139",
                        "P-Trap Kit, %s|Adjustable trap with all washers and nuts.|EA|14",
                        "Drain Cleaner Auger, %s|Hand-cranked auger for clearing blocked sinks.|EA|17"),
                CategoryContent.of("DEMO-REPAIR-KITS", "Repair kits", "Universal,Single Handle,Two Handle,Compact,Deluxe",
                        "Faucet Cartridge Replacement Kit, %s|Cartridge, O-rings and instructions for common faucets.|EA|16",
                        "Washer and Seal Assortment, %s|Two hundred assorted washers and seals.|EA|12",
                        "Supply Line Pair, %s|Braided stainless supply lines with 3/8 inch fittings.|EA|13",
                        "Plumber's Tape and Putty Set, %s|Thread tape and putty for leak-free joints.|EA|9"),
                CategoryContent.of("DEMO-ORGANIZERS", "Sink organizers", "Small,Medium,Large,Bamboo,Steel",
                        "Over-Sink Dish Rack, %s|Collapsible rack that fits over the sink.|EA|34",
                        "Sponge Caddy, %s|Holder for sponges and brushes that fastens inside the sink.|EA|9",
                        "Roll-Up Drying Mat, %s|Silicone mat that lies across the sink.|EA|18",
                        "Under-Sink Shelf, %s|Two-tier shelf that works around pipes.|EA|29"),
                CategoryContent.of("DEMO-CLEANING", "Cleaning and care", "16 oz,32 oz,Citrus,Fragrance Free,Refill",
                        "Stainless Steel Polish, %s|Removes fingerprints and leaves a streak-free shine.|EA|7",
                        "Limescale Remover, %s|Dissolves limescale around taps and drains.|EA|8",
                        "Granite Sink Cleaner, %s|Gentle cleaner for composite and granite sinks.|EA|9",
                        "Drain Freshener Tablets, %s|Tablets that keep disposers and drains smelling fresh.|EA|6")));

    private DemoProductContent() {}

    /** @param company 0 to 2 @return the company's categories in display order (always six) */
    static List<Category> categories(int company) {
        return COMPANIES.get(company).stream().map(CategoryContent::category).toList();
    }

    /**
     * Builds the company's products. The first {@link #CORE_PRODUCTS} are fixed so that the guided scenarios keep
     * their meaning: sink, tap, drain assembly, valve cartridge and seal kit. The first {@value #EACH_ONLY_PREFIX}
     * are always sold by the each, because the opening stock and replenishment examples use that unit. After that the
     * categories alternate, so even the smallest size has products in every category.
     * @param company 0 to 2
     * @param count number of products
     * @param random the part's seeded generator, used for price spread
     * @return the products in creation order
     */
    static List<Product> products(int company, int count, SplittableRandom random) {
        List<CategoryContent> categories = COMPANIES.get(company);
        List<Product> products = new ArrayList<>(count);
        java.util.Set<String> names = new java.util.HashSet<>();
        // {category, item} of the sink, tap, drain, valve cartridge and seal kit roles; all are sold by the each.
        int[][] core = new int[][][] {{{0, 0}, {0, 1}, {1, 1}, {2, 0}, {2, 1}}, {{0, 0}, {1, 0}, {2, 0}, {3, 2}, {3, 3}},
                {{0, 0}, {1, 0}, {2, 0}, {3, 0}, {3, 1}}}[company];
        for (int n = 0; n < count; n++) {
            if (n < CORE_PRODUCTS) {
                CategoryContent category = categories.get(core[n][0]);
                Product fixed = product(core[n][0], category.items().get(core[n][1]), category.variants().getFirst(), 0, 0);
                names.add(fixed.name());
                products.add(fixed);
                continue;
            }
            int slot = n - CORE_PRODUCTS;
            int categoryIndex = slot % categories.size();
            CategoryContent category = categories.get(categoryIndex);
            List<Item> items = n < EACH_ONLY_PREFIX
                    ? category.items().stream().filter(i -> i.unit().equals("EA")).toList() : category.items();
            int round = slot / categories.size();
            int combinations = items.size() * category.variants().size();
            int percent = random.nextInt(-8, 13);
            Product candidate;
            do {
                int pick = round % combinations;
                candidate = product(categoryIndex, items.get(pick % items.size()),
                        category.variants().get(pick / items.size() % category.variants().size()),
                        round / combinations, percent);
                round++;
            } while (!names.add(candidate.name()));
            products.add(candidate);
        }
        return products;
    }

    private static Product product(int categoryIndex, Item item, String variant, int pass, int percent) {
        String name = item.name().formatted(variant) + (pass > 0 ? " Mk " + (pass + 1) : "");
        BigDecimal price = new BigDecimal(item.price()).multiply(BigDecimal.valueOf(100 + percent))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        return new Product(name, item.description(), categoryIndex, item.unit(), price);
    }
}
