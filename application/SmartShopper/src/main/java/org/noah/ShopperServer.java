package org.noah;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.List;

final class ShopperServer implements HttpHandler {
    private final GroceryCatalog catalog;
    private final AddressLookup lookup = new AddressLookup();
    private final String home;
    private final String script;
    private final String style;
    private final byte[] logo;
    private final byte[] pitch;

    ShopperServer(Path root) throws IOException
    {
        // Load the catalog and page files once at startup
        catalog = new GroceryCatalog(root.resolve("data"));
        Path web = root.resolve("web");
        home = Files.readString(web.resolve("index.html"))
                .replace("<!-- ITEMS -->", itemRows(catalog));
        script = Files.readString(web.resolve("app.js"));
        style = Files.readString(web.resolve("style.css"));
        logo = Files.readAllBytes(web.resolve("images/logo.png"));
        pitch = Files.readAllBytes(web.resolve("images/infopitch.png"));
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException
    {
        // The browser asks for the page, CSS, JavaScript and images separately.
        switch (exchange.getRequestURI().getPath())
        {
            case "/" -> send(exchange, 200, "text/html", home);
            case "/app.js" -> send(exchange, 200, "text/javascript", script);
            case "/style.css" -> send(exchange, 200, "text/css", style);
            case "/images/logo.png" -> sendBytes(exchange, 200, "image/png", logo);
            case "/images/infopitch.png" -> sendBytes(exchange, 200, "image/png", pitch);
            case "/compare" -> compare(exchange);
            default -> send(exchange, 404, "text/plain", "Page unavailable.");
        }
    }

    private static String itemRows(GroceryCatalog catalog)
    {
        var html = new StringBuilder();
        // The Add button gets the item’s position in the catalog so we can find it later.
        for (int i = 0; i < catalog.items.size(); i++)
        {
            var item = catalog.items.get(i);
            html.append("""
                    <li class="product">
                      <span class="category-icon" aria-hidden="true">%s</span>
                      <div><strong>%s</strong><small>%s · %s</small></div>
                      <button type="button" data-item="%d" aria-label="Add %s">Add</button>
                    </li>
                    """.formatted(icon(item.category()), escape(item.name()), escape(item.size()),
                    escape(item.category()), i, escape(item.name())));
        }
        return html.toString();
    }

    private static String icon(String category)
    {
        return switch (category)
        {
            case "Bakery" -> "🍞";
            case "Beverages" -> "🧃";
            case "Breakfast" -> "🥣";
            case "Condiments" -> "🧂";
            case "Dairy" -> "🥛";
            case "Frozen" -> "🧊";
            case "Meat & Seafood" -> "🍗";
            case "Pantry" -> "🥫";
            case "Produce" -> "🥦";
            case "Snacks" -> "🍿";
            default -> "🛒";
        };
    }

    private void compare(HttpExchange exchange) throws IOException
    {
        if (!exchange.getRequestMethod().equals("POST"))
        {
            exchange.getResponseHeaders().set("Allow", "POST");
            send(exchange, 405, "text/plain", "Use the comparison form.");
            return;
        }
        // Tell the browser to skip caching comparison responses.
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        // Read one extra byte so we can tell if the form went over the limit
        byte[] body = exchange.getRequestBody().readNBytes(8193);
        if (body.length > 8192)
        {
            send(exchange, 413, "text/plain", "The comparison form is too large.");
            return;
        }
        var cart = new LinkedHashMap<GroceryCatalog.Item, Integer>();
        String address = "";
        String query = new String(body, StandardCharsets.UTF_8);
        try
        {
            // The form sends the catalog index in each item field name
            for (String parameter : query.split("&"))
            {
                // The form looks like address=...&item12=2. Split each field at its first equals sign.
                String[] pair = parameter.split("=", 2);
                if (pair.length != 2)
                {
                    continue;
                }
                String value = URLDecoder.decode(pair[1], StandardCharsets.UTF_8);
                if (pair[0].equals("address"))
                {
                    address = value.strip();
                }
                else if (pair[0].startsWith("item"))
                {
                    // item12 means catalog item at index 12. The value is how many to buy.
                    var item = catalog.items.get(Integer.parseInt(pair[0].substring(4)));
                    int quantity = Integer.parseInt(value);
                    if (quantity < 1 || quantity > 99)
                    {
                        throw new IllegalArgumentException();
                    }
                    // One quantity per item. The milk does not get a second vote.
                    cart.put(item, quantity);
                }
            }
        }
        catch (IllegalArgumentException | IndexOutOfBoundsException invalid)
        {
            send(exchange, 400, "text/plain", "Use quantities from 1 to 99.");
            return;
        }
        if (address.isBlank() || address.length() > 200 || cart.isEmpty())
        {
            send(exchange, 400, "text/plain", "Enter a street address and add at least one item.");
            return;
        }

        // Look up the shopper address
        GroceryCatalog.Location origin;
        try
        {
            // The Census lookup turns the street address into coordinates for the distance math.
            origin = lookup.find(address);
        }
        catch (InterruptedException interrupted)
        {
            Thread.currentThread().interrupt();
            send(exchange, 503, "text/plain", "Address lookup was interrupted. Try again.");
            return;
        }
        catch (IOException unavailable)
        {
            send(exchange, 503, "text/plain", "Address lookup is unavailable. Try again in a moment.");
            return;
        }
        if (origin == null)
        {
            send(exchange, 422, "text/plain", "Address not found. Include the street number, city, and state or ZIP code.");
            return;
        }
        // Send just the comparison HTML. JavaScript puts it inside the results section.
        send(exchange, 200, "text/html", resultRows(GroceryCatalog.compare(catalog.stores, cart, origin)));
    }

    private static String resultRows(List<GroceryCatalog.Result> results)
    {
        if (results.isEmpty())
        {
            return "<p>No store in the dataset carries every item on this list.</p>";
        }
        // closest store with the whole list
        var cheapest = results.get(0);
        var nearest = cheapest;
        for (var result : results)
        {
            if (Double.compare(result.miles(), nearest.miles()) < 0)
            {
                nearest = result;
            }
        }
        var html = new StringBuilder();
        for (var result : results)
        {
            // The first result is the cheapest, closest gets its own label
            boolean winner = result == cheapest;
            html.append(String.format(Locale.US, """
                    <details %s>
                      <summary>%s%s<strong>%s</strong>
                        <span>%s · %.1f mi</span><b>$%s</b>
                      </summary>
                      <ul class="prices">
                    """, winner ? "open" : "",
                    winner ? "<span class=\"best\">Lowest total</span>" : "",
                    result == nearest ? "<span class=\"best\">Closest complete basket</span>" : "",
                    escape(result.store().name()), escape(result.store().address()),
                    result.miles(), result.total().toPlainString()));
            for (var line : result.lines())
            {
                html.append("<li>%s · %s <span>%d × $%s</span></li>".formatted(
                        escape(line.item().name()), escape(line.offer().brand()), line.quantity(),
                        line.offer().price().toPlainString()));
            }
            html.append("</ul></details>");
        }
        return html.toString();
    }

    // Keep characters like & and < from turning into HTML markup.
    private static String escape(String value)
    {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    private static void send(HttpExchange exchange, int status, String type, String body) throws IOException
    {
        sendBytes(exchange, status, type + "; charset=UTF-8", body.getBytes(StandardCharsets.UTF_8));
    }

    private static void sendBytes(HttpExchange exchange, int status, String type, byte[] bytes) throws IOException
    {
        // Close the exchange after sending the reply, even if writing the body fails.
        try (exchange)
        {
            exchange.getResponseHeaders().set("Content-Type", type);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
        }
    }
}
