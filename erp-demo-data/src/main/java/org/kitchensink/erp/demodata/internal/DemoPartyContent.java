// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.SplittableRandom;
import org.kitchensink.erp.crm.api.AccountType;

/**
 * Customers, suppliers and employees of the three demo companies with plausible names, contacts and roles
 * (REQ-0002-R6, R8, R15). All names are invented; organisation names combine invented stems with a business type, and
 * personal names combine common given names with invented family names, so any resemblance is coincidental.
 * E-mail addresses use {@code example.invalid}. Pure and deterministic given the generator; creates nothing.
 * <p>
 * Revenue concentration: the first fifth of the customers, in creation order, are the key accounts that later
 * history stages favour; {@link #keyAccountCount(int)} defines that fifth and {@link #pick(SplittableRandom, int)}
 * draws an index so that about two thirds of the draws land on it.
 */
final class DemoPartyContent {
    /** One customer or supplier with its first contact. */
    record Party(String name, AccountType type, String contactName, String contactTitle, String email) {}

    /** One employee: display name including the role, and the role alone. */
    record Employee(String displayName, String role) {}

    private static final String[][] CUSTOMER_STEMS = {
            {"Rheinwald", "Altmühl", "Hartfeld", "Lindenau", "Brunnthal", "Eichfeld", "Sonnenberg", "Wiesengrund", "Falkenau",
                    "Kaltenbach", "Tannhof", "Weidenau", "Birkenhain", "Steinfurt", "Moorbek", "Hohenfeld"},
            {"Copperfield", "Harbourside", "Alderquay", "Willowmere", "Thornbury Vale", "Marlowe Row", "Ashgrove", "Bramwell",
                    "Kestrel", "Fenwick", "Larkspur", "Oakhampton", "Pemberley Green", "Redwater", "Saltmarsh", "Wexcombe"},
            {}};
    private static final String[][] CUSTOMER_TYPES = {
            {"Küchenbau GmbH", "Sanitärtechnik GmbH", "Gebäudetechnik AG", "Installationen GmbH", "Großhandel KG",
                    "Möbelwerkstätten GmbH", "Haustechnik GmbH"},
            {"Hotel", "Bistro", "Brasserie", "Catering Ltd", "Kitchen Supplies Ltd", "Canteen Services", "Café & Bakery",
                    "Gastro Pub", "Hotel Group", "Fish & Chip Shop"},
            {}};
    private static final String[] TOWNS = {"Aldmouth", "Brackenfold", "Carrowby", "Dunmere", "Eastvale", "Fernhollow",
            "Glenmarsh", "Hartlow", "Ivybridge Green", "Kingsford Mere", "Lowick Bay", "Marlbrook"};
    private static final String[][] SUPPLIER_STEMS = {
            {"Alpenguss", "Edelstahl Nordmark", "Messingwerk Ruhr", "Präzisionsdreherei Keller", "Dichtungstechnik Aue",
                    "Armaturenguss Weser", "Verpackung Südhang", "Kupferrohr Elbtal"},
            {"Northern Steel", "Britannia Taps", "Castlegate Plumbing", "Clearwater Fittings", "Ironbridge Catering",
                    "Mersey Drainage", "Pennine Hygiene", "Severn Pipework"},
            {"Pacific Faucet", "Heartland Drains", "Summit Home Products", "Lakeshore Hardware", "Prairie Supply",
                    "Cascade Sink", "Redwood Organizers", "Bluegrass Cleaning"}};
    private static final String[][] SUPPLIER_TYPES = {
            {"GmbH", "KG", "Werke GmbH", "AG"}, {"Ltd", "Supplies Ltd", "& Co", "Manufacturing Ltd"},
            {"Inc.", "Co.", "Distribution LLC", "Industries"}};
    private static final String[][] GIVEN = {
            {"Anna", "Lukas", "Katrin", "Jonas", "Sabine", "Felix", "Marlene", "Tobias", "Heidi", "Matthias", "Ingrid",
                    "Stefan", "Claudia", "Rainer", "Nadine", "Dieter", "Birgit", "Florian", "Petra", "Henrik"},
            {"Oliver", "Charlotte", "Harry", "Amelia", "George", "Poppy", "Callum", "Isla", "Rhys", "Freya", "Alfie",
                    "Imogen", "Euan", "Megan", "Dominic", "Holly", "Rory", "Sophie", "Gareth", "Niamh"},
            {"Emily", "Jacob", "Madison", "Ethan", "Hannah", "Logan", "Ashley", "Tyler", "Brittany", "Dylan", "Kayla",
                    "Austin", "Megan", "Cody", "Jenna", "Trevor", "Shannon", "Brandon", "Whitney", "Derek"}};
    private static final String[][] MIDDLE_NAMES = {
            {"Marie", "Elisabeth", "Klara", "Theresa", "Johanna", "Louise", "Amalia", "Sophie"},
            {"Rose", "Anne", "Grace", "Louise", "Jane", "Elizabeth", "May", "Claire"},
            {"Marie", "Ann", "Grace", "Louise", "Jane", "Elizabeth", "Mae", "Claire"}};
    private static final String[][] FAMILY = {
            {"Brandtner", "Kellerhoff", "Vogelsang", "Reinhold", "Scheffler", "Altenburg", "Weidmann", "Hartwig", "Lindqvist",
                    "Osterhoff", "Tannert", "Falkner", "Bergmeier", "Rosenthal", "Eberling", "Kranzler", "Hollweg", "Seidlitz",
                    "Mühlbauer", "Zinnecker", "Dornfeld", "Wendeborn", "Gruenwald", "Rothenberg", "Stollberg"},
            {"Ashworth", "Pendlebury", "Trelawney", "Haverford", "Cartmell", "Bickerstaff", "Winterbourne", "Garrity", "Penhaligon",
                    "Aldridge", "Fairweather", "Cranmere", "Dewhurst", "Ellerby", "Hawkesworth", "Ingleby", "Kettlewell", "Lockhart",
                    "Marchbanks", "Netherton", "Oldroyd", "Prendergast", "Quenby", "Radcliffe-Moore", "Strickland"},
            {"Vandermeer", "Holloway", "Brightwater", "Kincaid-Lowe", "Sandoval-Reyes", "Whitcomb", "Delacroix", "Ostrander",
                    "Fairbanks", "Thackeray", "Montgomery-Hale", "Pellegrin", "Blackwood", "Castellano", "Dunleavy", "Everhart",
                    "Fitzgerald-Cole", "Gallagher-Ross", "Hargrove", "Iverson", "Jamieson-Park", "Kowalczyk", "Lindgren", "Maddox",
                    "Navarro-Bell"}};
    private static final String[][] ROLES = {
            {"Production Planner", "CNC Operator", "Quality Inspector", "Warehouse Clerk", "Buyer", "Sales Engineer",
                    "Accountant", "Maintenance Technician", "Welder", "Logistics Coordinator"},
            {"Account Manager", "Credit Controller", "Warehouse Operative", "Delivery Driver", "Purchasing Assistant",
                    "Sales Administrator", "Accounts Clerk", "Customer Service Adviser", "Stock Controller", "Branch Manager"},
            {"Customer Service Agent", "Fulfillment Associate", "Merchandiser", "Marketing Specialist", "Returns Clerk",
                    "Warehouse Lead", "Accounts Receivable Clerk", "Content Editor", "Store Operations Manager", "Buyer"}};
    private static final String[] BUYER_TITLES = {"Purchasing Manager", "Head Chef", "Owner", "Procurement Lead",
            "Operations Manager", "Estates Manager", "Site Manager"};
    private static final String[] SUPPLIER_TITLES = {"Sales Desk", "Key Account Manager", "Order Desk", "Export Sales"};

    private DemoPartyContent() {}

    /** @param customers number of customers @return how many of them, from the first one, are key accounts */
    static int keyAccountCount(int customers) {
        return Math.max(1, customers / 5);
    }

    /**
     * Draws an index in {@code [0, count)} skewed towards low indexes: roughly two thirds of the draws fall in the
     * first fifth, so a minority of customers or products carries most of the volume (REQ-0002-R8).
     * @param random seeded generator
     * @param count number of candidates, at least one
     * @return the chosen index
     */
    static int pick(SplittableRandom random, int count) {
        double u = random.nextDouble();
        return Math.min(count - 1, (int) (count * u * u * u * u));
    }

    /**
     * Creates customers. Organisations for the manufacturer and the wholesaler, private persons for the online retailer.
     * @param company 0 to 2
     * @param count number of customers
     * @param random the part's seeded generator
     * @return the customers in creation order
     */
    static List<Party> customers(int company, int count, SplittableRandom random) {
        Set<String> used = new HashSet<>();
        List<Party> parties = new ArrayList<>(count);
        List<String> stems = shuffled(CUSTOMER_STEMS[company], random);
        List<String> families = shuffled(FAMILY[company], random);
        for (int n = 0; n < count; n++) {
            if (company == 2) {
                String name = person(company, random, used, families, n);
                parties.add(new Party(name, AccountType.PERSON, name, "Account holder", email(name, "mail")));
            } else {
                String name = unique(used, random, stems, n, CUSTOMER_TYPES[company], true);
                parties.add(new Party(name, AccountType.ORGANIZATION, personName(company, random, null, n),
                        BUYER_TITLES[random.nextInt(BUYER_TITLES.length)], null));
            }
        }
        return withEmails(parties);
    }

    /**
     * Creates suppliers: component and material producers for the manufacturer, manufacturers and distributors for
     * the others.
     * @param company 0 to 2
     * @param count number of suppliers
     * @param random the part's seeded generator
     * @return the suppliers in creation order
     */
    static List<Party> suppliers(int company, int count, SplittableRandom random) {
        Set<String> used = new HashSet<>();
        List<Party> parties = new ArrayList<>(count);
        List<String> stems = shuffled(SUPPLIER_STEMS[company], random);
        for (int n = 0; n < count; n++) {
            String name = unique(used, random, stems, n, SUPPLIER_TYPES[company], true);
            parties.add(new Party(name, AccountType.ORGANIZATION, personName(company, random, null, n),
                    SUPPLIER_TITLES[random.nextInt(SUPPLIER_TITLES.length)], null));
        }
        return withEmails(parties);
    }

    /**
     * Creates employees with a role each.
     * @param company 0 to 2
     * @param count number of employees
     * @param random the part's seeded generator
     * @return the employees in creation order
     */
    static List<Employee> employees(int company, int count, SplittableRandom random) {
        Set<String> used = new HashSet<>();
        List<Employee> employees = new ArrayList<>(count);
        List<String> families = shuffled(FAMILY[company], random);
        for (int n = 0; n < count; n++) {
            String role = ROLES[company][n % ROLES[company].length];
            employees.add(new Employee(person(company, random, used, families, n) + " — " + role, role));
        }
        return employees;
    }

    private static List<Party> withEmails(List<Party> parties) {
        List<Party> result = new ArrayList<>(parties.size());
        for (Party party : parties) {
            result.add(party.email() != null ? party : new Party(party.name(), party.type(), party.contactName(),
                    party.contactTitle(), email(party.contactName(), slug(party.name()))));
        }
        return result;
    }

    /** Picks the stem in rotation first, so the first rows differ, then at random if the combination is taken. */
    private static String unique(Set<String> used, SplittableRandom random, List<String> stems, int n, String[] types,
                                 boolean towns) {
        for (int attempt = 0; attempt < 40; attempt++) {
            String stem = attempt == 0 ? stems.get(n % stems.size()) : stems.get(random.nextInt(stems.size()));
            String name = stem + " " + types[random.nextInt(types.length)];
            if (attempt >= 12 && towns) name += " (" + TOWNS[random.nextInt(TOWNS.length)] + ")";
            if (used.add(name)) return name;
        }
        for (int ordinal = 2; ; ordinal++) {
            String name = stems.get(random.nextInt(stems.size())) + " " + types[random.nextInt(types.length)] + " " + ordinal;
            if (used.add(name)) return name;
        }
    }

    private static String person(int company, SplittableRandom random, Set<String> used, List<String> families, int n) {
        for (int attempt = 0; attempt < 40; attempt++) {
            String name = personName(company, random, families, attempt == 0 ? n : random.nextInt(families.size()));
            if (used.add(name)) return name;
        }
        for (String middle : MIDDLE_NAMES[company]) {
            for (String given : GIVEN[company]) {
                for (String family : families) {
                    String name = given + " " + middle + " " + family;
                    if (used.add(name)) return name;
                }
            }
        }
        throw new IllegalArgumentException("Not enough unique names for demo data.");
    }

    /** A contact name; the family name comes from the rotation when one is given, else at random. */
    private static String personName(int company, SplittableRandom random, List<String> families, int n) {
        String family = families == null ? FAMILY[company][random.nextInt(FAMILY[company].length)]
                : families.get(n % families.size());
        return GIVEN[company][random.nextInt(GIVEN[company].length)] + " " + family;
    }

    private static List<String> shuffled(String[] values, SplittableRandom random) {
        List<String> list = new ArrayList<>(List.of(values));
        for (int i = list.size() - 1; i > 0; i--) {
            java.util.Collections.swap(list, i, random.nextInt(i + 1));
        }
        return list;
    }

    /** Lower-case ASCII slug of a name for use in a fictional e-mail address. */
    static String slug(String text) {
        String ascii = Normalizer.normalize(text.replace("ß", "ss"), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String slug = ascii.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        return slug.isEmpty() ? "demo" : slug;
    }

    private static String email(String person, String domain) {
        return slug(person).replace('-', '.') + "@" + domain + ".example.invalid";
    }
}
