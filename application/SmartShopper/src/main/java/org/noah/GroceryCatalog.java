package org.noah;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

final class GroceryCatalog {

    // A searchable grocery item with its package size and category
    record Item(String name, String size, String category) {}

    // The brand and unit price a store offers for an item
    record Offer(String brand, BigDecimal price) {}

    // A store address, its coordinates, and its cheapest offer for each item
    record Store(String name, String address, Location location, Map<Item, Offer> offers) {}

    // One item in the basket with its quantity and the store’s offer
    record Line(Item item, int quantity, Offer offer) {}

    // A store’s distance, full basket total, and item breakdown
    record Result(Store store, double miles, BigDecimal total, List<Line> lines) {}

    final List<Item> items;
    final List<Store> stores;

    // Coordinates used to measure straight line distance
    record Location(double latitude, double longitude) {

        double milesTo(Location other)
        {
            // Straight line miles on a sphere. The roads can sit this one out. Some Magic Math to help a friend in need
            double lat = Math.toRadians(latitude);
            double otherLat = Math.toRadians(other.latitude);
            double halfLon = Math.toRadians(other.longitude - longitude) / 2;
            double a = Math.pow(Math.sin((otherLat - lat) / 2), 2)
                    + Math.cos(lat) * Math.cos(otherLat) * Math.pow(Math.sin(halfLon), 2);
            return 3958.8 * 2 * Math.asin(Math.sqrt(Math.min(1, a)));
        }
    }



    GroceryCatalog(Path data) throws IOException
    {
        // Load store coordinates by ID
        Map<String, Location> locations = new HashMap<>();
        for (String row : Files.readAllLines(data.resolve("locations.csv")).stream().skip(1).toList())
        {
            String[] fields = row.split(",", -1);
            locations.put(fields[0], new Location(Double.parseDouble(fields[1]), Double.parseDouble(fields[2])));
        }

        // Load the prices and build the item list
        Map<String, Store> storesById = new LinkedHashMap<>();
        // Brands share a search result when the item and package size match
        Set<Item> uniqueItems = new LinkedHashSet<>();
        for (String row : Files.readAllLines(data.resolve("louisville_grocery_prices.csv")).stream().skip(1).toList())
        {
            // The supplied file has no quoted fields or embedded commas.
            String[] fields = row.split(",", -1);
            Item item = new Item(fields[7], fields[10], fields[9]);
            uniqueItems.add(item);
            String storeId = fields[0];
            Store store = storesById.get(storeId);
            if (store == null)
            {
                Location location = Objects.requireNonNull(locations.get(storeId),
                        "Missing coordinates for " + storeId);
                store = new Store(fields[1], fields[2], location, new HashMap<>());
                storesById.put(storeId, store);
            }

            //keep the cheapest brand for this item and size
            Offer offer = new Offer(fields[8], new BigDecimal(fields[11]));
            Offer previous = store.offers().get(item);
            if (previous == null || offer.price().compareTo(previous.price()) < 0)
            {
                store.offers().put(item, offer);
            }
        }
        List<Item> sortedItems = new ArrayList<>();
        for (Item item : uniqueItems)
        {
            // Find the first item that belongs after this one
            int index = 0;
            while (index < sortedItems.size())
            {
                Item current = sortedItems.get(index);
                int nameOrder = item.name().compareTo(current.name());
                if (nameOrder < 0 || (nameOrder == 0 && item.size().compareTo(current.size()) < 0))
                {
                    break;
                }
                index++;
            }
            sortedItems.add(index, item);
        }
        items = List.copyOf(sortedItems);
        stores = List.copyOf(storesById.values());
    }

    static List<Result> compare(List<Store> stores, Map<Item, Integer> cart, Location origin)
    {
        if (cart.isEmpty())
        {
            return List.of();
        }
        List<Result> results = new ArrayList<>();
        for (Store store : stores)
        {
            // Skip stores missing anything from the list
            if (!store.offers().keySet().containsAll(cart.keySet()))
            {
                continue;
            }
            BigDecimal total = BigDecimal.ZERO;
            List<Line> lines = new ArrayList<>();
            for (var entry : cart.entrySet())
            {
                Offer offer = store.offers().get(entry.getKey());
                // BigDecimal keeps the pennies from wandering off
                total = total.add(offer.price().multiply(BigDecimal.valueOf(entry.getValue())));
                lines.add(new Line(entry.getKey(), entry.getValue(), offer));
            }
            double miles = origin.milesTo(store.location());

            // Find where this store goes, comparing distance only when prices tie
            int index = 0;
            while (index < results.size())
            {
                Result current = results.get(index);
                int priceOrder = total.compareTo(current.total());
                if (priceOrder < 0 || (priceOrder == 0 && Double.compare(miles, current.miles()) < 0))
                {
                    break;
                }
                index++;
            }
            results.add(index, new Result(store, miles, total, lines));
        }
        return results;
    }
}
