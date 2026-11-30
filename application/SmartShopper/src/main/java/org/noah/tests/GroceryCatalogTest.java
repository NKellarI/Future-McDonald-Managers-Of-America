package org.noah;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.noah.GroceryCatalog.*;

public class GroceryCatalogTest {
    private static final Item MILK = new Item("Milk", "1 gal", "Dairy");
    private static final Item BREAD = new Item("Bread", "1 loaf", "Bakery");
    private static final Location ORIGIN = new Location(38.25, -85.75);
    private static final Location FARTHER = new Location(38.35, -85.75);

    public static void main(String[] args)
    {
        ranksCompleteBasketsByQuantityAdjustedTotal();
        breaksEqualTotalsByDistance();
        System.out.println("2 tests passed");
    }

    // Check totals with quantities and a store missing an item
    private static void ranksCompleteBasketsByQuantityAdjustedTotal()
    {
        Store incomplete = new Store("Incomplete", "", ORIGIN, Map.of(MILK, offer("0.50")));
        Store nearby = store("Nearby", ORIGIN, "4.00", "1.00");
        Store cheap = store("Cheaper basket", FARTHER, "2.00", "2.00");
        var results = GroceryCatalog.compare(List.of(incomplete, nearby, cheap), Map.of(MILK, 2, BREAD, 1), ORIGIN);
        check(results.size() == 2, "Only the two complete stores should be ranked");
        Result first = results.get(0);
        Result second = results.get(1);
        check(first.store().equals(cheap), "The cheapest complete basket should win");
        check(second.store().equals(nearby), "The incomplete store should be excluded");
        check(first.total().equals(new BigDecimal("6.00")), "The cheaper basket should total $6.00");
        check(second.total().equals(new BigDecimal("9.00")), "The nearby basket should total $9.00");

        System.out.printf("PASS - Basket pricing: 2 milks and 1 bread cost $%s at %s and $%s at %s.%n",
                first.total().toPlainString(), first.store().name(),
                second.total().toPlainString(), second.store().name());
        System.out.printf("       %s ranked first. %s was excluded because it had no bread.%n",
                first.store().name(), incomplete.name());
    }

    // Make sure the closer store wins a tie
    private static void breaksEqualTotalsByDistance()
    {
        Store far = store("Far", FARTHER, "3.00", "2.00");
        Store near = store("Near", ORIGIN, "2.00", "3.00");
        var results = GroceryCatalog.compare(List.of(far, near), Map.of(MILK, 1, BREAD, 1), ORIGIN);
        check(results.size() == 2, "Both stores should be ranked in the tie");
        Result first = results.get(0);
        Result second = results.get(1);
        BigDecimal tiedTotal = new BigDecimal("5.00");
        check(first.total().equals(tiedTotal) && second.total().equals(tiedTotal),
                "Both stores should have the same $5.00 total");
        check(first.store().equals(near) && second.store().equals(far),
                "The closer store should win on an equal total");
        check(first.miles() == 0 && second.miles() > 0, "Distance should reflect the origin");

        System.out.printf(Locale.US, "PASS - Distance tie-break: both baskets cost $%s. "
                        + "%s (%.2f mi) ranked ahead of %s (%.2f mi).%n",
                first.total().toPlainString(), first.store().name(), first.miles(),
                second.store().name(), second.miles());
    }

    private static Store store(String name, Location location, String milk, String bread)
    {
        return new Store(name, "", location, Map.of(MILK, offer(milk), BREAD, offer(bread)));
    }

    private static Offer offer(String price)
    {
        return new Offer("Test brand", new BigDecimal(price));
    }

    private static void check(boolean passed, String message)
    {
        if (!passed) throw new AssertionError(message);
    }
}
