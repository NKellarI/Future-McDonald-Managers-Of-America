# Smart Shopper

Smart Shopper is a Java web prototype   for building a grocery list and comparing the cost of buying it at a single Louisville store. It uses Java's built in HTTP server, plain HTML/CSS/JavaScript, and synthetic price data.

## Run with Docker

Run these commands from the folder containing this README and the Dockerfile.

```sh
docker build --target app -t smart-shopper .
docker run --rm -p 127.0.0.1:8080:8080 smart-shopper
```

Open http://localhost:8080. Enter your street address with the city and state or ZIP, search by item or category, add items, and adjust quantities or remove items. Choose **Compare stores** to see the lowest total and the closest store that can fill the list. Expand each result for item prices. You can change the address and compare again.

## Run the two unit tests in a separate container

```sh
docker build --target test -t smart-shopper-tests .
docker run --rm smart-shopper-tests
```

The tests cover quantity-adjusted totals, exclusion of stores missing a basket item, and the distance tie breaker.

## How it works

- `Main.java` finds the app files and starts the server. `ShopperServer.java` serves the GUI and handles comparison requests. `AddressLookup.java` resolves the shopper’s address through the U.S. Census Geocoder.
- `GroceryCatalog.java` loads the data and calculates store totals and distances.
- `data/louisville_grocery_prices.csv` is the supplied synthetic dataset in its original format. The loader expects its existing column order and unquoted fields.
- `data/locations.csv` contains coordinates returned by the Census Geocoder for all 13 store addresses in the supplied data, keyed by store ID. Refresh these coordinates if you change the store addresses.
- `web/` contains the page, styles, and shopping list interactions. Search results show a category icon. The header logo and the graphic under **About Smart Shopper** come from the [team repository](https://github.com/NKellarI/Future-McDonald-Managers-Of-America/tree/main/SmartShopper%20Website/images).

The list compares each item's package size using the cheapest available brand at each store. Only stores that can fill the whole list are ranked. The lowest subtotal comes first, with equal subtotals ordered by straight line distance. Comparisons require internet access to geocode the shopper’s address. The app submits the address only when you compare and does not save it. Refreshing the page clears the current list.
